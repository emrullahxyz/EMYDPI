package main

import (
	"bytes"
	"context"
	"crypto/tls"
	"crypto/x509"
	"io"
	"net"
	"net/http"
	"net/http/httptest"
	"testing"
	"time"
)

func TestScope(t *testing.T) {
	for _, tc := range []struct {
		host    string
		mask    int
		allowed bool
	}{
		{"CDN.DiscordApp.COM.", discord, true}, {"gamejoin.roblox.com", roblox, true},
		{"discord.gg", roblox, false}, {"ro.blox.com", 3, true}, {"badroblox.com", 3, false},
		{"discord.com.example.org", 3, false}, {"", 3, false},
		{"example.org", customApps, true}, {"example.org", 3, false},
		{"example.org", discord | customApps, true}, {"", customApps, false}, {"", 7, false},
	} {
		if selected(tc.host, tc.mask) != tc.allowed {
			t.Error(tc.host)
		}
	}
}

func sampleHello(t *testing.T) []byte {
	t.Helper()
	a, b := net.Pipe()
	defer a.Close()
	defer b.Close()
	go tls.Client(a, &tls.Config{ServerName: "gateway.discord.gg"}).Handshake()
	return firstRecord(b)
}

func TestClientHello(t *testing.T) {
	data := sampleHello(t)
	name, off := serverName(data)
	if name != "gateway.discord.gg" || !bytes.HasPrefix(data[off:], []byte(name)) {
		t.Fatal(name, off)
	}
	for n := 0; n < len(data); n++ {
		if host, _ := serverName(data[:n]); host != "" {
			t.Fatalf("accepted %d", n)
		}
		if !bytes.Equal(firstRecord(bytes.NewReader(data[:n])), data[:n]) {
			t.Fatalf("lost data at %d", n)
		}
	}
	for _, method := range methods {
		var wire bytes.Buffer
		if err := sendHello(&wire, data, off, len(name), method); err != nil {
			t.Fatal(err)
		}
		var body []byte
		for wire.Len() != 0 {
			rec := firstRecord(&wire)
			if len(rec) < 6 || !bytes.Equal(rec[:3], data[:3]) {
				t.Fatal(method)
			}
			body = append(body, rec[5:]...)
		}
		if !bytes.Equal(body, data[5:]) {
			t.Fatal(method)
		}
	}
}

func TestRelayTLS(t *testing.T) {
	// httptest supplies a cert for example.com. Trust that specific cert only.
	server := httptest.NewTLSServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) { io.WriteString(w, "ok") }))
	defer server.Close()
	roots := x509.NewCertPool()
	roots.AddCert(server.Certificate())
	for _, method := range append([]string{"auto"}, methods...) {
		t.Run(method, func(t *testing.T) {
			ctx, cancel := context.WithTimeout(t.Context(), 5*time.Second)
			defer cancel()
			p := proxy{ctx: ctx, services: customApps, method: method}
			a, b := net.Pipe()
			defer b.Close()
			addr := server.Listener.Addr().String()
			remote := p.connect("tcp", addr)
			if remote == nil {
				t.Fatal("dial")
			}
			go p.serveTCP(a, remote, addr, true)
			client := tls.Client(b, &tls.Config{ServerName: "example.com", RootCAs: roots})
			client.SetDeadline(time.Now().Add(4 * time.Second))
			if _, err := io.WriteString(client, "GET / HTTP/1.0\r\nHost: example.com\r\n\r\n"); err != nil {
				t.Fatal(err)
			}
			data, err := io.ReadAll(client)
			if err != nil || !bytes.HasSuffix(data, []byte("ok")) {
				t.Fatal(err, string(data))
			}
			if _, ok := p.preferred.Load("example.com"); ok != (method == "auto") {
				t.Fatal("method cache")
			}
		})
	}
}

func TestDNS(t *testing.T) {
	query := []byte{55, 11, 1, 0, 0, 1, 0, 0, 0, 0, 0, 0, 1, 'a', 0, 0, 1, 0, 1}
	reply := bytes.Clone(query)
	reply[2] |= 128
	ts := httptest.NewTLSServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		body, _ := io.ReadAll(r.Body)
		if !bytes.Equal(query, body) || r.Header.Get("Content-Type") != "application/dns-message" {
			t.Error("bad request")
		}
		if r.URL.Path == "/bad" {
			w.Write(query)
			return
		}
		w.Write(reply)
	}))
	defer ts.Close()
	r := resolver{client: ts.Client(), urls: []string{ts.URL + "/bad", ts.URL + "/good"}}
	if !bytes.Equal(r.query(t.Context(), query), reply) {
		t.Fatal("fallback")
	}
	r.urls = r.urls[:1]
	if r.query(t.Context(), query)[3]&15 != 2 {
		t.Fatal("want SERVFAIL")
	}
}

func TestAutoRetry(t *testing.T) {
	record := sampleHello(t)
	host, off := serverName(record)
	ctx, cancel := context.WithTimeout(t.Context(), 4*time.Second)
	defer cancel()
	p := proxy{ctx: ctx, method: "auto"}
	listener, err := net.Listen("tcp4", "127.0.0.1:0")
	if err != nil {
		t.Fatal(err)
	}
	defer listener.Close()
	first, failed := net.Pipe()
	failed.Close()
	client, app := net.Pipe()
	defer client.Close()
	defer app.Close()
	go func() {
		c, err := listener.Accept()
		if err != nil {
			return
		}
		defer c.Close()
		c.SetDeadline(time.Now().Add(3 * time.Second))
		if bytes.Equal(firstRecord(c), record) {
			c.Write([]byte{22, 3, 3, 0, 1})
		}
	}()
	result := make(chan net.Conn, 1)
	go func() { result <- p.handshake(client, first, listener.Addr().String(), record, host, off) }()
	app.SetReadDeadline(time.Now().Add(4 * time.Second))
	var header [5]byte
	if _, err := io.ReadFull(app, header[:]); err != nil {
		t.Fatal(err)
	}
	c := <-result
	if c == nil {
		t.Fatal("no connection")
	}
	c.Close()
	if method, _ := p.preferred.Load(host); method != "splitsni" {
		t.Fatal(method)
	}
}
