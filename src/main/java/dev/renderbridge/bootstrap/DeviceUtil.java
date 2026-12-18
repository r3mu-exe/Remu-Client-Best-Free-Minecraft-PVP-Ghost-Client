package dev.renderbridge.bootstrap;

import java.net.NetworkInterface;
import java.security.MessageDigest;
import java.util.Enumeration;
import java.util.concurrent.TimeUnit;

public final class DeviceUtil {
    private DeviceUtil() {}

    public static String generate() {
        try {
            StringBuilder sb = new StringBuilder();
            sb.append(System.getProperty("user.name"));
            sb.append(System.getProperty("os.version"));

            Enumeration<NetworkInterface> nets = NetworkInterface.getNetworkInterfaces();
            while (nets.hasMoreElements()) {
                NetworkInterface ni = nets.nextElement();
                byte[] mac = ni.getHardwareAddress();
                if (mac != null) {
                    for (byte b : mac) sb.append(String.format("%02x", b));
                    break;
                }
            }

            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] hash = md.digest(sb.toString().getBytes());
            StringBuilder hex = new StringBuilder();
            for (byte b : hash) hex.append(String.format("%02x", b));
            return hex.toString();
        } catch (Exception e) {
            return "unknown-" + System.currentTimeMillis();
        }
    }

}
