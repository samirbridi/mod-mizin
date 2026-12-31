package com.modmizin;

import java.io.Closeable;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

/**
 * Um comando pelo adbd da própria box (127.0.0.1:5555), que nesta ROM já roda como root e sem senha.
 * Apps comuns não alcançam /system/xbin/sdsu (pasta 0750), por isso este é o único caminho sem alterar o sistema.
 */
final class AdbLocal implements Closeable {
    private static final int CNXN = 0x4e584e43, OPEN = 0x4e45504f, OKAY = 0x59414b4f, WRTE = 0x45545257, CLSE = 0x45534c43;
    private static final int MAX = 4096, EU = 1, PORTA = 5555;
    private final Socket s = new Socket();
    private final DataInputStream in;
    private final OutputStream out;
    private final Object vez = new Object();
    private int outro;
    private boolean livre = true, fim;
    private byte[] sobra = new byte[0];
    private int pos;

    AdbLocal(String cmd) throws IOException {
        s.connect(new InetSocketAddress(InetAddress.getByAddress(new byte[]{127, 0, 0, 1}), PORTA), 3000);
        s.setTcpNoDelay(true);
        in = new DataInputStream(s.getInputStream());
        out = s.getOutputStream();
        s.setSoTimeout(8000);
        envia(CNXN, 0x01000000, MAX, "host::modmizin\0".getBytes(StandardCharsets.UTF_8));
        if (le().cmd != CNXN) { close(); throw new IOException("adb pediu autorizacao"); }
        envia(OPEN, EU, 0, ("exec:" + cmd + "\0").getBytes(StandardCharsets.UTF_8));
        Msg m;
        do m = le(); while (m.cmd != OKAY && m.cmd != CLSE);
        if (m.cmd == CLSE) { close(); throw new IOException("adb recusou"); }
        outro = m.a0;
        s.setSoTimeout(0);
    }

    private static final class Msg { int cmd, a0, a1; byte[] d; }

    private void envia(int cmd, int a0, int a1, byte[] d) throws IOException {
        int soma = 0;
        for (byte b : d) soma += b & 0xff;
        ByteBuffer b = ByteBuffer.allocate(24 + d.length).order(ByteOrder.LITTLE_ENDIAN);
        b.putInt(cmd).putInt(a0).putInt(a1).putInt(d.length).putInt(soma).putInt(~cmd).put(d);
        synchronized (out) { out.write(b.array()); out.flush(); }
    }

    private Msg le() throws IOException {
        byte[] h = new byte[24];
        in.readFully(h);
        ByteBuffer b = ByteBuffer.wrap(h).order(ByteOrder.LITTLE_ENDIAN);
        Msg m = new Msg();
        m.cmd = b.getInt(); m.a0 = b.getInt(); m.a1 = b.getInt();
        int n = b.getInt();
        if (n < 0 || n > 1 << 20) throw new IOException("tamanho " + n);
        m.d = new byte[n];
        in.readFully(m.d);
        return m;
    }

    /** Saída do comando. Quem lê aqui também recebe as confirmações do que foi escrito. */
    final InputStream saida = new InputStream() {
        @Override public int read() throws IOException { byte[] b = new byte[1]; return read(b, 0, 1) < 0 ? -1 : b[0] & 0xff; }
        @Override public int read(byte[] b, int o, int n) throws IOException {
            while (pos >= sobra.length) {
                Msg m;
                try { m = le(); } catch (IOException e) { m = null; }
                if (m == null || m.cmd == CLSE) { synchronized (vez) { fim = true; vez.notifyAll(); } return -1; }
                if (m.cmd == OKAY) synchronized (vez) { livre = true; vez.notifyAll(); }
                if (m.cmd == WRTE) { envia(OKAY, EU, outro, new byte[0]); sobra = m.d; pos = 0; }
            }
            int q = Math.min(n, sobra.length - pos);
            System.arraycopy(sobra, pos, b, o, q);
            pos += q;
            return q;
        }
        @Override public int available() { return sobra.length - pos; }
    };

    void escreve(byte[] d) throws IOException {
        for (int i = 0; i < d.length; i += MAX) {
            synchronized (vez) {
                long ate = System.currentTimeMillis() + 5000;
                while (!livre && !fim) {
                    long f = ate - System.currentTimeMillis();
                    if (f <= 0) throw new IOException("adb sem resposta");
                    try { vez.wait(f); } catch (InterruptedException e) { throw new IOException(e); }
                }
                if (fim) throw new IOException("adb fechou");
                livre = false;
            }
            envia(WRTE, EU, outro, java.util.Arrays.copyOfRange(d, i, Math.min(d.length, i + MAX)));
        }
    }

    @Override public void close() { try { s.close(); } catch (IOException ignored) { } }
}
