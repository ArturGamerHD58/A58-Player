package main

import (
	"encoding/json"
	"net"
	"os"
	"time"
)

func (s *AppState) startUDPDiscovery() {
	addr := &net.UDPAddr{IP: net.IPv4zero, Port: DiscoveryUDPPort}
	conn, err := net.ListenUDP("udp4", addr)
	if err != nil {
		return
	}

	// Listener goroutine
	go func() {
		defer conn.Close()
		buf := make([]byte, 2048)
		for {
			n, remoteAddr, err := conn.ReadFromUDP(buf)
			if err != nil {
				return
			}
			var pkt DiscoveryPacket
			if json.Unmarshal(buf[:n], &pkt) != nil {
				continue
			}
			if pkt.Role == "android" && remoteAddr != nil && (remoteAddr.IP.IsPrivate() || remoteAddr.IP.IsLoopback()) {
				port := pkt.Port
				if port <= 0 {
					port = DefaultAndroidPort
				}
				s.mu.Lock()
				s.discoveredPhoneIP = remoteAddr.IP.String()
				s.discoveredName = pkt.Name
				s.discoveredPort = port
				s.lastSeenUnix = time.Now().Unix()
				s.mu.Unlock()

				if pkt.Type == "discover" {
					s.sendUDPUnicast(conn, remoteAddr)
				}
			}
		}
	}()

	// Periodic announcer/discoverer goroutine
	go func() {
		s.broadcastPresence("discover")
		ticker := time.NewTicker(8 * time.Second)
		defer ticker.Stop()
		for range ticker.C {
			s.broadcastPresence("announce")
		}
	}()
}

func (s *AppState) sendUDPUnicast(conn *net.UDPConn, target *net.UDPAddr) {
	hostname, _ := os.Hostname()
	s.mu.RLock()
	port := s.cfg.ListenPort
	s.mu.RUnlock()

	pkt := DiscoveryPacket{
		Type: "announce",
		Role: "pc",
		Name: hostname,
		Port: port,
	}
	raw, err := json.Marshal(pkt)
	if err != nil {
		return
	}
	_, _ = conn.WriteToUDP(raw, target)
}

func (s *AppState) broadcastPresence(pktType string) {
	hostname, _ := os.Hostname()
	s.mu.RLock()
	port := s.cfg.ListenPort
	s.mu.RUnlock()

	pkt := DiscoveryPacket{
		Type: pktType,
		Role: "pc",
		Name: hostname,
		Port: port,
	}
	raw, err := json.Marshal(pkt)
	if err != nil {
		return
	}

	targets := collectBroadcastAddresses()
	for _, bcastIP := range targets {
		c, err := net.DialUDP("udp4", nil, &net.UDPAddr{IP: bcastIP, Port: DiscoveryUDPPort})
		if err != nil {
			continue
		}
		_, _ = c.Write(raw)
		_ = c.Close()
	}
}

func collectBroadcastAddresses() []net.IP {
	seen := map[string]bool{"255.255.255.255": true}
	out := []net.IP{net.IPv4bcast}

	ifaces, err := net.Interfaces()
	if err != nil {
		return out
	}
	for _, iface := range ifaces {
		if iface.Flags&net.FlagUp == 0 || iface.Flags&net.FlagLoopback != 0 {
			continue
		}
		addrs, err := iface.Addrs()
		if err != nil {
			continue
		}
		for _, a := range addrs {
			ipNet, ok := a.(*net.IPNet)
			if !ok {
				continue
			}
			ip4 := ipNet.IP.To4()
			mask := ipNet.Mask
			if ip4 == nil || len(mask) != 4 {
				continue
			}
			bcast := net.IPv4(
				ip4[0]|^mask[0],
				ip4[1]|^mask[1],
				ip4[2]|^mask[2],
				ip4[3]|^mask[3],
			)
			key := bcast.String()
			if !seen[key] {
				seen[key] = true
				out = append(out, bcast)
			}
		}
	}
	return out
}

func listLocalLANIPs() []string {
	var ips []string
	ifaces, err := net.Interfaces()
	if err != nil {
		return ips
	}
	for _, iface := range ifaces {
		if iface.Flags&net.FlagUp == 0 || iface.Flags&net.FlagLoopback != 0 {
			continue
		}
		addrs, _ := iface.Addrs()
		for _, a := range addrs {
			if ipNet, ok := a.(*net.IPNet); ok {
				if ip4 := ipNet.IP.To4(); ip4 != nil {
					ips = append(ips, ip4.String())
				}
			}
		}
	}
	return ips
}
