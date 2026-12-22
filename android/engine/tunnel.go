package main

import (
	"context"
	"errors"
	"net"
	"os"
	"strconv"
	"sync"
	"time"

	"golang.org/x/sys/unix"
	"gvisor.dev/gvisor/pkg/buffer"
	"gvisor.dev/gvisor/pkg/tcpip"
	"gvisor.dev/gvisor/pkg/tcpip/adapters/gonet"
	"gvisor.dev/gvisor/pkg/tcpip/header"
	"gvisor.dev/gvisor/pkg/tcpip/link/channel"
	"gvisor.dev/gvisor/pkg/tcpip/network/ipv4"
	"gvisor.dev/gvisor/pkg/tcpip/network/ipv6"
	"gvisor.dev/gvisor/pkg/tcpip/stack"
	"gvisor.dev/gvisor/pkg/tcpip/transport/tcp"
	"gvisor.dev/gvisor/pkg/tcpip/transport/udp"
	"gvisor.dev/gvisor/pkg/waiter"
)

type tunnel struct {
	*proxy
	cancel context.CancelFunc
	dev    *os.File
	link   *channel.Endpoint
	stack  *stack.Stack
	pumps  sync.WaitGroup
}

func destination(id stack.TransportEndpointID) string {
	return net.JoinHostPort(id.LocalAddress.String(), strconv.Itoa(int(id.LocalPort)))
}

func (t *tunnel) tcpRequest(req *tcp.ForwarderRequest) {
	id := req.ID()
	addr := destination(id)
	var remote net.Conn
	// Dial before accepting the local SYN so dual-stack clients can fall
	// back to IPv4 when the underlying network has no IPv6 connectivity.
	if addr != dnsAddress {
		remote = t.connect("tcp", addr)
		if remote == nil {
			req.Complete(true)
			return
		}
	}
	var q waiter.Queue
	ep, err := req.CreateEndpoint(&q)
	req.Complete(err != nil)
	if err != nil {
		if remote != nil {
			remote.Close()
		}
		return
	}
	t.serveTCP(gonet.NewTCPConn(&q, ep), remote, addr, id.LocalPort == 443)
}

func (t *tunnel) udpRequest(req *udp.ForwarderRequest) {
	var q waiter.Queue
	ep, err := req.CreateEndpoint(&q)
	if err == nil {
		go t.serveUDP(gonet.NewUDPConn(&q, ep), destination(req.ID()))
	}
}

func start(fd, services int, method string) (*tunnel, error) {
	// Keep the Java ParcelFileDescriptor independently owned. Nonblocking
	// mode lets Go's poller interrupt a pending TUN read on shutdown.
	dup, err := unix.FcntlInt(uintptr(fd), unix.F_DUPFD_CLOEXEC, 0)
	if err != nil {
		return nil, err
	}
	if err = unix.SetNonblock(dup, true); err != nil {
		unix.Close(dup)
		return nil, err
	}
	ctx, cancel := context.WithCancel(context.Background())
	s := stack.New(stack.Options{
		NetworkProtocols:   []stack.NetworkProtocolFactory{ipv4.NewProtocol, ipv6.NewProtocol},
		TransportProtocols: []stack.TransportProtocolFactory{tcp.NewProtocol, udp.NewProtocol},
	})
	t := &tunnel{
		proxy:  &proxy{ctx: ctx, services: services, method: method, resolver: newResolver(), dialer: net.Dialer{Timeout: 6 * time.Second}},
		cancel: cancel, dev: os.NewFile(uintptr(dup), "tun"), link: channel.New(256, 1500, ""), stack: s,
	}
	s.SetTransportProtocolHandler(tcp.ProtocolNumber, tcp.NewForwarder(s, 0, 128, t.tcpRequest).HandlePacket)
	s.SetTransportProtocolHandler(udp.ProtocolNumber, udp.NewForwarder(s, t.udpRequest).HandlePacket)
	if s.CreateNIC(1, t.link) != nil || s.SetPromiscuousMode(1, true) != nil || s.SetSpoofing(1, true) != nil {
		t.close()
		return nil, errors.New("cannot configure TUN")
	}
	s.SetRouteTable([]tcpip.Route{
		{Destination: header.IPv4EmptySubnet, NIC: 1},
		{Destination: header.IPv6EmptySubnet, NIC: 1},
	})
	t.pumps.Add(2)
	go t.readPackets()
	go t.writePackets()
	return t, nil
}

func (t *tunnel) readPackets() {
	defer t.pumps.Done()
	defer t.cancel()
	data := make([]byte, 65535)
	for {
		n, err := t.dev.Read(data)
		if err != nil || n == 0 {
			return
		}
		var proto tcpip.NetworkProtocolNumber
		switch data[0] >> 4 {
		case 4:
			proto = ipv4.ProtocolNumber
		case 6:
			proto = ipv6.ProtocolNumber
		default:
			continue
		}
		pkt := stack.NewPacketBuffer(stack.PacketBufferOptions{Payload: buffer.MakeWithData(data[:n])})
		t.link.InjectInbound(proto, pkt)
		pkt.DecRef()
	}
}

func (t *tunnel) writePackets() {
	defer t.pumps.Done()
	defer t.cancel()
	for {
		pkt := t.link.ReadContext(t.ctx)
		if pkt == nil {
			return
		}
		view := pkt.ToView()
		_, err := t.dev.Write(view.AsSlice())
		view.Release()
		pkt.DecRef()
		if err != nil && !errors.Is(err, unix.ENOBUFS) {
			return
		}
	}
}

func (t *tunnel) close() {
	t.cancel()
	t.dev.Close()
	t.pumps.Wait()
	t.stack.Destroy()
	t.link.Close()
	t.resolver.client.CloseIdleConnections()
}

func main() {}
