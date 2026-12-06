#!/usr/bin/env python3
import socket, sys
s = socket.create_connection(("127.0.0.1", 7777))
f = s.makefile("rw", encoding="utf-8")
cmds = sys.argv[1:] or [l.rstrip("\n") for l in sys.stdin if l.strip() and not l.startswith("//")]
for c in cmds:
    f.write(c + "\n"); f.flush()
    out = []
    for line in f:
        if line.rstrip("\n") == ".": break
        out.append(line.rstrip("\n"))
    print("> " + c + "\n" + "\n".join(out))
