package net.uzaktan.kumanda;

import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InterfaceAddress;
import java.net.NetworkInterface;
import java.net.SocketTimeoutException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Aynı Wi-Fi ağındaki bilgisayarları bulur. */
final class Kesif {
    static final int KAPI = 48651;
    private static final Pattern AD = Pattern.compile("\"ad\":\"([^\"\\\\]{1,64})\"");

    private Kesif() {}

    /** IP adresi -> bilgisayar adı */
    static Map<String, String> bul(int sureMs) {
        Map<String, String> sonuc = new LinkedHashMap<String, String>();
        DatagramSocket s = null;
        try {
            s = new DatagramSocket();
            s.setBroadcast(true);
            byte[] soru = "UKM1?".getBytes("UTF-8");
            List<InetAddress> hedefler = hedefler();
            long bitis = System.nanoTime() + sureMs * 1000000L;
            long sonraki = 0;
            byte[] b = new byte[512];
            while (true) {
                long simdi = System.nanoTime();
                if (simdi >= bitis) break;
                if (sonraki == 0 || simdi >= sonraki) {
                    for (InetAddress h : hedefler) {
                        try {
                            s.send(new DatagramPacket(soru, soru.length, h, KAPI));
                        } catch (Exception yok) { /* bu ağ kartı yayın desteklemiyor */ }
                    }
                    sonraki = simdi + 400000000L;
                }
                s.setSoTimeout(200);
                DatagramPacket p = new DatagramPacket(b, b.length);
                try {
                    s.receive(p);
                } catch (SocketTimeoutException e) {
                    continue;
                }
                Matcher m = AD.matcher(new String(b, 0, p.getLength(), "UTF-8"));
                if (m.find()) sonuc.put(p.getAddress().getHostAddress(), m.group(1));
            }
        } catch (Exception e) {
            // ağ yok: boş liste
        } finally {
            if (s != null) s.close();
        }
        return sonuc;
    }

    private static List<InetAddress> hedefler() throws Exception {
        Set<InetAddress> h = new HashSet<InetAddress>();
        h.add(InetAddress.getByName("255.255.255.255"));
        for (NetworkInterface n : Collections.list(NetworkInterface.getNetworkInterfaces())) {
            if (!n.isUp()) continue;
            for (InterfaceAddress a : n.getInterfaceAddresses()) {
                if (a.getAddress() instanceof Inet4Address && a.getBroadcast() != null) h.add(a.getBroadcast());
            }
        }
        return new ArrayList<InetAddress>(h);
    }
}
