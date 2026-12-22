package main

import (
	"encoding/binary"
	"io"
	"strings"
	"time"
)

// Discord and Roblox retain the service boundaries from linux/emydpi.py
// unless the user explicitly selects additional Android packages.
const (
	discord    = 1
	roblox     = 2
	customApps = 4
)

var zones = map[int][]string{
	discord: {"discord.com", "discord.gg", "discord.media", "discord.co", "discord.new", "discord.gift", "discord.dev", "discordapp.com", "discordapp.net", "discordcdn.com"},
	roblox:  {"roblox.com", "ro.blox.com"},
}

func selected(host string, services int) bool {
	host = strings.TrimSuffix(strings.ToLower(host), ".")
	// The VPN routes only explicitly selected Android packages. Additional
	// apps do not have a predefined domain list. Require a parsed SNI even
	// in this mode so non-TLS and incomplete handshakes pass through intact.
	if services&customApps != 0 {
		return host != ""
	}
	for bit, domains := range zones {
		if services&bit == 0 {
			continue
		}
		for _, d := range domains {
			if host == d || strings.HasSuffix(host, "."+d) {
				return true
			}
		}
	}
	return false
}

// TLS length-prefixed vectors. Reject truncated or inconsistent lengths.
type cursor []byte

func (p *cursor) take(n int) []byte {
	if n > len(*p) {
		*p = nil
		return nil
	}
	data := (*p)[:n]
	*p = (*p)[n:]
	return data
}
func (p *cursor) vector(width int) cursor {
	size := p.take(width)
	if size == nil {
		return nil
	}
	n := 0
	for _, b := range size {
		n = n*256 + int(b)
	}
	return p.take(n)
}

// Return the offset within the entire record, including its 5-byte header.
func serverName(record []byte) (string, int) {
	if len(record) < 9 || record[0] != 22 || record[1] != 3 || record[5] != 1 {
		return "", 0
	}
	p := cursor(record[3:])
	handshake := p.vector(2)
	if handshake == nil || len(p) != 0 {
		return "", 0
	}
	handshake.take(1)
	body := handshake.vector(3)
	if len(handshake) != 0 || body.take(34) == nil || body.vector(1) == nil || body.vector(2) == nil || body.vector(1) == nil {
		return "", 0
	}
	ext := body.vector(2)
	if len(body) != 0 {
		return "", 0
	}
	for len(ext) >= 4 {
		kind := binary.BigEndian.Uint16(ext.take(2))
		value := ext.vector(2)
		if kind != 0 {
			continue
		}
		names := value.vector(2)
		if len(value) != 0 || len(names) < 3 || names.take(1)[0] != 0 {
			break
		}
		name := names.vector(2)
		if len(names) != 0 || len(name) == 0 || len(name) > 253 {
			break
		}
		for _, b := range name {
			if !(b >= 'a' && b <= 'z' || b >= 'A' && b <= 'Z' || b >= '0' && b <= '9' || b == '.' || b == '-') {
				return "", 0
			}
		}
		return strings.ToLower(string(name)), len(record) - len(ext) - len(name)
	}
	return "", 0
}

// Keep every byte already consumed, even for non-TLS and short reads.
func firstRecord(r io.Reader) []byte {
	var h [5]byte
	n, err := io.ReadFull(r, h[:1])
	if err != nil || h[0] != 22 {
		return h[:n]
	}
	n, err = io.ReadFull(r, h[1:])
	if err != nil || h[1] != 3 {
		return h[:1+n]
	}
	size := int(binary.BigEndian.Uint16(h[3:]))
	if size > 16384 {
		return h[:]
	}
	data := make([]byte, 5+size)
	copy(data, h[:])
	n, _ = io.ReadFull(r, data[5:])
	return data[:5+n]
}

func tlsRecord(header, body []byte) []byte {
	b := make([]byte, 5+len(body))
	copy(b, header[:3])
	binary.BigEndian.PutUint16(b[3:], uint16(len(body)))
	copy(b[5:], body)
	return b
}

var methods = []string{"tlsrecmid", "splitsni", "tlsrec", "split2", "tlsrec2", "multi"}

func fragments(record []byte, off, size int, method string) [][]byte {
	mid := off + size/2
	switch method {
	case "splitsni":
		return [][]byte{record[:2], record[2:mid], record[mid:]}
	case "split2":
		return [][]byte{record[:2], record[2:]}
	case "multi":
		parts := [][]byte{tlsRecord(record, record[5:off])}
		for i := off; i < off+size; i += 3 {
			parts = append(parts, tlsRecord(record, record[i:min(i+3, off+size)]))
		}
		if off+size < len(record) {
			parts = append(parts, tlsRecord(record, record[off+size:]))
		}
		return parts
	case "tlsrec":
		mid = off + 1
	case "tlsrec2":
		mid = 10
	case "tlsrecmid":
	default:
		return [][]byte{record}
	}
	return [][]byte{tlsRecord(record, record[5:mid]), tlsRecord(record, record[mid:])}
}

func sendHello(w io.Writer, record []byte, off, size int, method string) error {
	for i, part := range fragments(record, off, size, method) {
		if i != 0 && method != "multi" {
			time.Sleep(5 * time.Millisecond)
		}
		if _, err := w.Write(part); err != nil {
			return err
		}
	}
	return nil
}
