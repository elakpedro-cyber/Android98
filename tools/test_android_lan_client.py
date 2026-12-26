#!/usr/bin/env python3
"""One-shot client for the explicit LANCHECK.EXE diagnostic in Neo98.
Run from a PC on the same trusted Wi-Fi/hotspot; only a private IPv4 is accepted.
No scan, router settings, files, authentication, or internet request.
"""
import argparse
import ipaddress
import socket
import time

CHALLENGE=b"NEO98-LAN-0414"
RESPONSE=b"NEO98-LAN-PASS"
PORT=39743
PRIVATE=[ipaddress.IPv4Network(x) for x in ("10.0.0.0/8","172.16.0.0/12","192.168.0.0/16")]

def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument("ip",type=ipaddress.IPv4Address)
    args=parser.parse_args()
    if not any(args.ip in subnet for subnet in PRIVATE):
        parser.error("Use a trusted private LAN address.")
    address=(str(args.ip), PORT)
    deadline=time.monotonic()+12
    while True:
        try:
            tcp=socket.create_connection(address, timeout=1)
            break
        except OSError:
            if time.monotonic()>=deadline:
                raise
            time.sleep(.2)
    with tcp:
        tcp.settimeout(3)
        source=tcp.getsockname()[0]
        tcp.sendall(CHALLENGE)
        data=b""
        while len(data)<len(RESPONSE):
            chunk=tcp.recv(len(RESPONSE)-len(data))
            if not chunk:break
            data+=chunk
        if data!=RESPONSE:raise RuntimeError("TCP echo did not match")
        print("TCP LAN PASS",flush=True)
    with socket.socket(socket.AF_INET,socket.SOCK_DGRAM) as udp:
        udp.settimeout(3)
        udp.bind((source,0))
        print('UDP source:',udp.getsockname(),flush=True)
        udp.sendto(CHALLENGE,address)
        data,peer=udp.recvfrom(128)
        if data!=RESPONSE or peer!=address:raise RuntimeError("UDP echo did not match")
        udp.sendto(b"NEO98-LAN-ACK",address)
        print("UDP LAN PASS",flush=True)

if __name__=="__main__":
    main()
