"""Bancada do MOD Mizin: faz o papel do adbd da box para o app rodando no emulador.

O emulador com Google Play exige chave no adbd e nao da root. Aqui o app conversa com este programa (variante compilada com build.ps1 -Porta 5599)
e cada comando roda por `adb exec-out` como usuario shell, o bastante para testar telas, barra e divisao.
Uso: python mod_adbd_emulador.py CAMINHO_DO_ADB [serial]
"""
import socket, struct, subprocess, sys, threading

ADB, SER = sys.argv[1], (sys.argv[2] if len(sys.argv) > 2 else 'emulator-5554')
CNXN, OPEN, OKAY, WRTE, CLSE = 0x4e584e43, 0x4e45504f, 0x59414b4f, 0x45545257, 0x45534c43


def atende(s):
    f, tr, ps = s.makefile('rb'), threading.Lock(), None
    ok = threading.Semaphore(0)

    def envia(c, a=0, b=0, d=b''):
        with tr:
            s.sendall(struct.pack('<6I', c, a, b, len(d), sum(d) & 0xffffffff, c ^ 0xffffffff) + d)

    def sai(id_, p):
        while True:
            d = p.stdout.read1(4096)
            if not d:
                break
            envia(WRTE, 1, id_, d)
            ok.acquire(timeout=10)
        try:
            envia(CLSE, 1, id_)
        except OSError:
            pass
    try:
        while True:
            h = f.read(24)
            if len(h) < 24:
                break
            c, a, b, n, _, _ = struct.unpack('<6I', h)
            d = f.read(n)
            if c == CNXN:
                envia(CNXN, 0x01000000, 4096, b'device::\0')
            elif c == OPEN:
                cmd = d.rstrip(b'\0').decode().split(':', 1)[1]
                print('abriu', cmd[:90], flush=True)
                # exec-out nao repassa a entrada: usa shell -T
                ps = subprocess.Popen([ADB, '-s', SER, 'shell', '-T', cmd], stdin=subprocess.PIPE, stdout=subprocess.PIPE)
                envia(OKAY, 1, a)
                threading.Thread(target=sai, args=(a, ps), daemon=True).start()
            elif c == WRTE:
                ps.stdin.write(d)
                ps.stdin.flush()
                envia(OKAY, 1, a)
            elif c == OKAY:
                ok.release()
            elif c == CLSE:
                break
    except OSError as e:
        print('caiu', e, flush=True)
    finally:
        if ps:
            ps.stdin.close()
        s.close()
        print('fechou', flush=True)


sv = socket.create_server(('127.0.0.1', 15555))
print(subprocess.run([ADB, '-s', SER, 'reverse', 'tcp:5599', 'tcp:15555'], capture_output=True, text=True), flush=True)
while True:
    threading.Thread(target=atende, args=(sv.accept()[0],), daemon=True).start()
