package main

import (
	"bytes"
	"context"
	"encoding/binary"
	"io"
	"net"
	"net/http"
	"time"
)

const dnsAddress = "10.71.0.2:53"

type resolver struct {
	client *http.Client
	urls   []string
}

func newResolver() resolver {
	return resolver{
		client: &http.Client{
			Transport:     &http.Transport{ForceAttemptHTTP2: true, IdleConnTimeout: 45 * time.Second},
			Timeout:       3 * time.Second,
			CheckRedirect: func(*http.Request, []*http.Request) error { return http.ErrUseLastResponse },
		},
		urls: []string{"https://1.1.1.1/dns-query", "https://8.8.8.8/dns-query"},
	}
}

// RFC 8484. Leave caching and TTL handling to Android's resolver.
func (r resolver) query(ctx context.Context, q []byte) []byte {
	if len(q) < 12 || q[2]&0x80 != 0 {
		return nil
	}
	for _, url := range r.urls {
		req, err := http.NewRequestWithContext(ctx, http.MethodPost, url, bytes.NewReader(q))
		if err != nil {
			continue
		}
		req.Header.Set("Content-Type", "application/dns-message")
		req.Header.Set("Accept", "application/dns-message")
		resp, err := r.client.Do(req)
		if err != nil {
			continue
		}
		data, err := io.ReadAll(io.LimitReader(resp.Body, 65536))
		resp.Body.Close()
		if err == nil && resp.StatusCode == 200 && len(data) >= 12 && len(data) <= 65535 &&
			data[2]&0x80 != 0 && bytes.Equal(q[:2], data[:2]) && data[3]&15 != 2 {
			return data
		}
	}
	// SERVFAIL, never retry over plaintext.
	return []byte{q[0], q[1], 0x80 | q[2]&1, 0x82, 0, 0, 0, 0, 0, 0, 0, 0}
}

func (r resolver) serve(ctx context.Context, c net.Conn, tcp bool) {
	buf := make([]byte, 65535)
	for {
		c.SetDeadline(time.Now().Add(15 * time.Second))
		var n int
		var err error
		if tcp {
			if _, err = io.ReadFull(c, buf[:2]); err != nil {
				return
			}
			n, err = io.ReadFull(c, buf[:binary.BigEndian.Uint16(buf)])
		} else {
			n, err = c.Read(buf)
		}
		if err != nil {
			return
		}
		reply := r.query(ctx, buf[:n])
		if reply == nil {
			return
		}
		if tcp {
			reply = append(binary.BigEndian.AppendUint16(nil, uint16(len(reply))), reply...)
		}
		if _, err = c.Write(reply); err != nil {
			return
		}
	}
}
