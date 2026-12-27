import sys
import struct

if len(sys.argv) < 2:
    print("Usage: python parse_screenshot.py <png-file>")
    sys.exit(2)

fn = sys.argv[1]
with open(fn, "rb") as f:
    sig = f.read(8)
    print("signature:", sig.hex())
    if sig != b'\x89PNG\r\n\x1a\n':
        print("INVALID PNG signature")
        sys.exit(1)

    while True:
        length_bytes = f.read(4)
        if len(length_bytes) < 4:
            print("EOF reading length")
            sys.exit(1)
        ln = struct.unpack(">I", length_bytes)[0]
        ct = f.read(4)
        if len(ct) < 4:
            print("EOF reading chunk type")
            sys.exit(1)
        if ct == b'IHDR':
            data = f.read(ln)
            width, height = struct.unpack(">II", data[:8])
            bit_depth = data[8]
            color_type = data[9]
            print(f"IHDR: width={width}, height={height}, bit_depth={bit_depth}, color_type={color_type}")
            break
        f.read(ln)
        f.read(4)  # CRC
