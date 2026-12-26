/* Steam portion adapted from softbad123/sanguosha-channel-login (MIT)
 * and @Clarrycy's unified login (Apache-2.0). Modified for a single,
 * transient Android OAuth attempt. See assets/NOTICE.txt. */
package net.jiangdu.sgs;

import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.HashMap;
import java.util.Map;

final class SteamFlow {
    static final String CALLBACK = "https://10th-ly-login.sanguosha.com/steam/oauth/callback.html";
    static final String EXCHANGE = "https://10th-ly-login.sanguosha.com/steam/oauth/login";
    static final String ORIGIN = "https://web.sanguosha.com";
    static final String GAME = ORIGIN + "/10/pc/index.php?channel_id=";
    private static final long TTL = 12 * 60 * 1000;
    private final long started;
    private final String state;
    private boolean consumed;

    SteamFlow(long now) {
        started = now;
        byte[] random = new byte[16];
        new SecureRandom().nextBytes(random);
        state = hex(random);
    }

    String url() {
        return "https://store.steampowered.com/oauth/login?mobileminimal=1&response_type=token&client_id=6730F3F4&l=schinese&state=" + state;
    }

    static boolean steam(String raw) {
        try {
            URI u = URI.create(raw);
            if (!"https".equals(u.getScheme())) return false;
            String a = u.getRawAuthority();
            return "store.steampowered.com".equals(a) || "login.steampowered.com".equals(a)
                || "steamcommunity.com".equals(a) || "help.steampowered.com".equals(a);
        } catch (RuntimeException e) { return false; }
    }

    static boolean callback(String raw) {
        return raw != null && (raw.equals(CALLBACK) || raw.startsWith(CALLBACK + "#") || raw.startsWith(CALLBACK + "?"));
    }

    private static void read(Map<String,String> fields, String raw) throws Exception {
        if (raw == null || raw.isEmpty()) return;
        if (raw.startsWith("?")) raw = raw.substring(1);
        for (String part : raw.split("&")) {
            if (part.isEmpty()) continue;
            int eq = part.indexOf('=');
            if (eq < 1) throw new IllegalArgumentException();
            String key = URLDecoder.decode(part.substring(0, eq), "UTF-8");
            String val = URLDecoder.decode(part.substring(eq+1), "UTF-8");
            if (fields.put(key, val) != null) throw new IllegalArgumentException();
        }
    }

    synchronized String consume(String raw, long now) throws Exception {
        if (consumed || now < started || now - started >= TTL || !callback(raw) || raw.length() > 32768)
            throw new IllegalArgumentException();
        consumed = true;
        URI u = URI.create(raw);
        Map<String,String> fields = new HashMap<>();
        read(fields, u.getRawQuery());
        read(fields, u.getRawFragment());
        String token = fields.get("access_token");
        if (!state.equals(fields.get("state")) || fields.containsKey("error") ||
            token == null || !token.matches("[A-Za-z0-9._~+/=-]{8,16384}") ||
            !fields.getOrDefault("steamid", "").matches("([0-9]{17})?") ||
            !fields.getOrDefault("expires_in","0").matches("[0-9]{1,10}"))
            throw new IllegalArgumentException();
        return token;
    }

    // Same form format as upstream steamSigned. Use the platform implementation.
    static byte[] form(String token, long seconds, String signingSuffix) throws Exception {
        if (signingSuffix == null || signingSuffix.trim().isEmpty()) throw new IllegalArgumentException();
        String text = "access_token=" + token + "&timestamp=" + seconds + signingSuffix;
        String sign = hex(MessageDigest.getInstance("MD5").digest(text.getBytes(StandardCharsets.UTF_8)));
        return ("access_token=" + URLEncoder.encode(token, "UTF-8") + "&timestamp=" + seconds + "&sign=" + sign)
            .getBytes(StandardCharsets.UTF_8);
    }

    private static String hex(byte[] bytes) {
        StringBuilder out = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) out.append(Character.forDigit((b >> 4) & 15,16)).append(Character.forDigit(b & 15,16));
        return out.toString();
    }
}
