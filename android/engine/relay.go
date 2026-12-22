package main

import (
	"context"
	"io"
	"net"
	"slices"
	"sync"
	"time"
)

type proxy struct {
	ctx       context.Context
	services  int
	method    string
	resolver  resolver
	preferred sync.Map
	dialer    net.Dialer
}

// Android's per-app allowlist excludes EMYDPI itself. Outbound sockets
// therefore use the underlying network, including DoH and UDP sockets.
func (p *proxy) connect(proto, addr string) net.Conn {
	c, err := p.dialer.DialContext(p.ctx, proto, addr)
	if err != nil {
		return nil
	}
	return c
}

func (p *proxy) serveTCP(client, remote net.Conn, addr string, https bool) {
	defer client.Close()
	cancel := context.AfterFunc(p.ctx, func() { client.Close() })
	defer cancel()
	if addr == dnsAddress {
		p.resolver.serve(p.ctx, client, true)
		return
	}
	if https {
		client.SetReadDeadline(time.Now().Add(5 * time.Second))
		record := firstRecord(client)
		client.SetReadDeadline(time.Time{})
		host, off := serverName(record)
		if selected(host, p.services) {
			remote = p.handshake(client, remote, addr, record, host, off)
			if remote == nil {
				return
			}
		} else if len(record) > 0 {
			remote.SetWriteDeadline(time.Now().Add(5 * time.Second))
			if _, err := remote.Write(record); err != nil {
				remote.Close()
				return
			}
			remote.SetWriteDeadline(time.Time{})
		}
	}
	defer remote.Close()
	stop := context.AfterFunc(p.ctx, func() { remote.Close() })
	defer stop()
	bridge(client, remote)
}

// Retry only the initial ClientHello, never application bytes. Once any
// server bytes reach the client the stream belongs to its TLS implementation.
func (p *proxy) handshake(client, remote net.Conn, addr string, record []byte, host string, off int) net.Conn {
	order := []string{p.method}
	if p.method == "auto" {
		order = slices.Clone(methods)
		if v, ok := p.preferred.Load(host); ok {
			if i := slices.Index(order, v.(string)); i > 0 {
				order[0], order[i] = order[i], order[0]
			}
		}
	}
	for i, method := range order {
		if i > 0 {
			remote = p.connect("tcp", addr)
			if remote == nil {
				return nil
			}
		}
		conn := remote
		stop := context.AfterFunc(p.ctx, func() { conn.Close() })
		remote.SetDeadline(time.Now().Add(3 * time.Second))
		var h [5]byte
		err := sendHello(remote, record, off, len(host), method)
		if err == nil {
			_, err = io.ReadFull(remote, h[:])
		}
		stop()
		if err == nil && (h[0] == 22 || i == len(order)-1) {
			if h[0] == 22 && p.method == "auto" {
				p.preferred.Store(host, method)
			}
			remote.SetDeadline(time.Time{})
			if _, err = client.Write(h[:]); err == nil {
				return remote
			}
			remote.Close()
			return nil
		}
		remote.Close()
	}
	return nil
}

func bridge(a, b net.Conn) {
	done := make(chan struct{}, 2)
	pipe := func(dst, src net.Conn) {
		_, err := io.Copy(dst, src)
		if half, ok := dst.(interface{ CloseWrite() error }); ok && err == nil {
			half.CloseWrite()
			dst.SetReadDeadline(time.Now().Add(30 * time.Second))
		} else {
			dst.Close()
			src.Close()
		}
		done <- struct{}{}
	}
	go pipe(a, b)
	pipe(b, a)
	<-done
}

func (p *proxy) serveUDP(client net.Conn, addr string) {
	defer client.Close()
	if addr == dnsAddress {
		p.resolver.serve(p.ctx, client, false)
		return
	}
	remote := p.connect("udp", addr)
	if remote == nil {
		return
	}
	defer remote.Close()
	stop := context.AfterFunc(p.ctx, func() { remote.Close() })
	defer stop()
	// One write per datagram, with an idle timeout shared by both directions.
	copyPackets := func(dst, src net.Conn) {
		buf := make([]byte, 65535)
		for {
			n, err := src.Read(buf)
			if err != nil {
				break
			}
			expiry := time.Now().Add(90 * time.Second)
			src.SetDeadline(expiry)
			dst.SetDeadline(expiry)
			if _, err = dst.Write(buf[:n]); err != nil {
				break
			}
		}
		dst.Close()
		src.Close()
	}
	go copyPackets(client, remote)
	copyPackets(remote, client)
}
