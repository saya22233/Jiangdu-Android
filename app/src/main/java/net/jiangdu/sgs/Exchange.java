/* Derived from the Steam channel contract in softbad123/sanguosha-channel-login.
 * Android HTTPS transport and schema checks. See assets/NOTICE.txt. */
package net.jiangdu.sgs;

import java.io.*;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONObject;

final class Exchange {
    static class Temporary extends IOException {}
    static class Refused extends Exception {
        Refused(String message) { super(message); }
    }
    private volatile HttpsURLConnection connection;
    private volatile boolean cancelled;

    void cancel() {
        cancelled = true;
        HttpsURLConnection c = connection;
        if (c != null) new Thread(c::disconnect).start();
    }

    static String read(InputStream input, int max) throws IOException {
        try (InputStream source = input; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            for (int n; (n=source.read(buf)) != -1;) {
                if (out.size() + n > max) throw new IOException();
                out.write(buf,0,n);
            }
            return out.toString("UTF-8");
        }
    }

    JSONObject run(String token) throws Exception {
        byte[] form = SteamFlow.form(token, System.currentTimeMillis()/1000, ChannelConfig.SIGNING_SUFFIX);
        HttpsURLConnection c = (HttpsURLConnection)new URL(SteamFlow.EXCHANGE).openConnection();
        connection = c;
        try {
            if (cancelled) throw new IOException();
            c.setUseCaches(false);
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(15000);
            c.setReadTimeout(30000);
            c.setRequestMethod("POST");
            c.setRequestProperty("Content-Type","application/x-www-form-urlencoded");
            c.setRequestProperty("Accept","application/json");
            c.setDoOutput(true);
            c.setFixedLengthStreamingMode(form.length);
            try (OutputStream os = c.getOutputStream()) { os.write(form); }
            int status = c.getResponseCode();
            if (status==502 || status==503 || status==504) throw new Temporary();
            if (status != 200) throw new Refused("游卡登录服务返回 HTTP " + status + "，请稍后再试。");
            return validate(new JSONObject(read(c.getInputStream(), 131072)));
        } finally {
            connection = null;
            c.disconnect();
        }
    }

    static JSONObject validate(JSONObject result) throws Exception {
        Object code = result.get("code");
        if (!(code instanceof Number) || ((Number)code).doubleValue()!=0)
            throw new Refused("游卡未接受这次登录" + (code instanceof Number ? "（代码 " + ((Number)code).intValue() + "）" : "") + "。请检查账号和手机时间，再重新授权。");
        JSONObject data = result.getJSONObject("data");
        String channel = data.getString("channel_id");
        if (!"320061".equals(channel) && !"120061".equals(channel))
            throw new Refused("返回的渠道不是 Steam，已取消进入游戏。");
        if (data.length()>64) throw new IllegalArgumentException();
        JSONObject safe = new JSONObject();
        for (Iterator<String> it=data.keys(); it.hasNext();) {
            String key = it.next();
            if (!key.matches("[a-zA-Z_$][a-zA-Z_$0-9]{0,63}") || key.equals("prototype") ||
                key.equals("constructor") || key.equals("__proto__")) continue;
            Object val = data.get(key);
            if (val instanceof String && ((String)val).length()>8192) throw new IllegalArgumentException();
            if (val instanceof String || val instanceof Number || val instanceof Boolean) safe.put(key,val);
        }
        for (String key : new String[]{"account","sign","token"}) {
            Object val = safe.get(key);
            if (!(val instanceof String || val instanceof Number) || val.toString().isEmpty()) throw new IllegalArgumentException();
            safe.put(key, val.toString());
        }
        double ts = safe.getDouble("timestamp");
        if (!(ts > 0 && ts < 1e14)) throw new IllegalArgumentException();
        safe.put("timestamp", ts);
        safe.put("channel_id", channel);
        return safe;
    }
}
