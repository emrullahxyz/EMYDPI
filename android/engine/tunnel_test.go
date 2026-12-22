package main

import (
	"bytes"
	"context"
	"io"
	"net"
	"os"
	"testing"
	"time"

	"golang.org/x/sys/unix"
	"gvisor.dev/gvisor/pkg/tcpip"
	"gvisor.dev/gvisor/pkg/tcpip/adapters/gonet"
	"gvisor.dev/gvisor/pkg/tcpip/header"
	"gvisor.dev/gvisor/pkg/tcpip/link/channel"
	"gvisor.dev/gvisor/pkg/tcpip/network/ipv4"
	"gvisor.dev/gvisor/pkg/tcpip/stack"
	"gvisor.dev/gvisor/pkg/tcpip/transport/tcp"
	"gvisor.dev/gvisor/pkg/tcpip/transport/udp"
)

// Emulate Android's side of TUN with a second stack, exchanging complete
// IP packets over a datagram socket pair. No root or /dev/net/tun needed.
func TestTunnel(t *testing.T) {
	fds, err := unix.Socketpair(unix.AF_UNIX, unix.SOCK_DGRAM|unix.SOCK_NONBLOCK, 0)
	if err != nil {
		t.Fatal(err)
	}
	vpn, err := start(fds[0], discord, "auto")
	unix.Close(fds[0])
	if err != nil {
		t.Fatal(err)
	}
	defer func() {
		if vpn != nil {
			vpn.close()
		}
	}()
	ctx, cancel := context.WithTimeout(t.Context(), 8*time.Second)
	s := stack.New(stack.Options{
		NetworkProtocols:   []stack.NetworkProtocolFactory{ipv4.NewProtocol},
		TransportProtocols: []stack.TransportProtocolFactory{tcp.NewProtocol, udp.NewProtocol},
	})
	app := &tunnel{proxy: &proxy{ctx: ctx, resolver: newResolver()}, cancel: cancel, dev: os.NewFile(uintptr(fds[1]), "client"), stack: s, link: channel.New(64, 1500, "")}
	defer app.close()
	if e := s.CreateNIC(1, app.link); e != nil {
		t.Fatal(e)
	}
	local := tcpip.AddrFrom4([4]byte{10, 71, 0, 1})
	if e := s.AddProtocolAddress(1, tcpip.ProtocolAddress{Protocol: ipv4.ProtocolNumber, AddressWithPrefix: local.WithPrefix()}, stack.AddressProperties{}); e != nil {
		t.Fatal(e)
	}
	s.SetRouteTable([]tcpip.Route{{Destination: header.IPv4EmptySubnet, NIC: 1}})
	app.pumps.Add(2)
	go app.readPackets()
	go app.writePackets()
	// Use a local non-loopback address. netstack rejects 127/8 on TUN.
	var ip net.IP
	addresses, err := net.InterfaceAddrs()
	if err != nil {
		t.Fatal(err)
	}
	for _, a := range addresses {
		if n, ok := a.(*net.IPNet); ok && !n.IP.IsLoopback() && n.IP.To4() != nil {
			ip = n.IP.To4()
			break
		}
	}
	if ip == nil {
		t.Skip("no non-loopback IPv4 address")
	}
	dst := tcpip.FullAddress{NIC: 1, Addr: tcpip.AddrFrom4Slice(ip)}
	tcpServer, err := net.Listen("tcp4", net.JoinHostPort(ip.String(), "0"))
	if err != nil {
		t.Fatal(err)
	}
	defer tcpServer.Close()
	go func() {
		c, err := tcpServer.Accept()
		if err == nil {
			defer c.Close()
			io.Copy(c, c)
		}
	}()
	dst.Port = uint16(tcpServer.Addr().(*net.TCPAddr).Port)
	stream, err := gonet.DialContextTCP(ctx, s, dst, ipv4.ProtocolNumber)
	if err != nil {
		t.Fatal(err)
	}
	defer stream.Close()
	echo(t, stream, bytes.Repeat([]byte("abc"), 3000))

	udpServer, err := net.ListenUDP("udp4", &net.UDPAddr{IP: ip})
	if err != nil {
		t.Fatal(err)
	}
	defer udpServer.Close()
	go func() {
		buf := make([]byte, 4096)
		for {
			n, addr, err := udpServer.ReadFromUDP(buf)
			if err != nil {
				return
			}
			udpServer.WriteToUDP(buf[:n], addr)
		}
	}()
	dst.Port = uint16(udpServer.LocalAddr().(*net.UDPAddr).Port)
	datagrams, err := gonet.DialUDP(s, nil, &dst, ipv4.ProtocolNumber)
	if err != nil {
		t.Fatal(err)
	}
	defer datagrams.Close()
	echo(t, datagrams, []byte("voice"))
	echo(t, datagrams, []byte("game"))

	// Stop while both the TCP stream and UDP endpoint are still open.
	stopped := make(chan struct{})
	go func(active *tunnel) {
		active.close()
		close(stopped)
	}(vpn)
	vpn = nil
	select {
	case <-stopped:
	case <-time.After(3 * time.Second):
		t.Fatal("stop blocked with active TCP and UDP connections")
	}
}

func echo(t *testing.T, c net.Conn, data []byte) {
	t.Helper()
	c.SetDeadline(time.Now().Add(3 * time.Second))
	if _, err := c.Write(data); err != nil {
		t.Fatal(err)
	}
	reply := make([]byte, len(data))
	if _, err := io.ReadFull(c, reply); err != nil {
		t.Fatal(err)
	}
	if !bytes.Equal(data, reply) {
		t.Fatal("payload changed")
	}
}
