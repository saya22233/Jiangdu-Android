package net.jiangdu.sgs;

import android.content.Context;
import android.content.SharedPreferences;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

/** UI-thread profile metadata. Browser cookies belong to the WebView profiles. */
final class AccountBook {
    static final String DEFAULT = "Default";
    private static final String ACTIVE = "profiles", PENDING = "pending", CURRENT = "current";
    private static final String NAME = "name.", BINDING = "binding.";
    private final SharedPreferences prefs;

    AccountBook(Context context) {
        prefs = context.getSharedPreferences("jiangdu_accounts", Context.MODE_PRIVATE);
    }

    // The order is stable across restarts. Only generated names are eligible for
    // browser profile deletion, even if the stored index becomes malformed.
    private List<String> index(String key) {
        List<String> result = new ArrayList<>();
        for (String id : prefs.getString(key, "").split(" ")) {
            if (id.matches("jd_[0-9a-f]{32}") && !result.contains(id)) result.add(id);
        }
        return result;
    }

    List<String> pending() { return index(PENDING); }

    List<String> ids() {
        List<String> list = index(ACTIVE);
        list.removeAll(pending());
        list.add(0, DEFAULT);
        return list;
    }

    private void requireActive(String id) {
        if (!ids().contains(id)) throw new IllegalArgumentException("这个账号已不存在，请重新选择。");
    }

    String current() {
        String id = prefs.getString(CURRENT, DEFAULT);
        return ids().contains(id) ? id : DEFAULT;
    }

    private String displayName(String id) {
        return prefs.getString(NAME + id, DEFAULT.equals(id) ? "默认账号" : "未命名账号");
    }

    String name(String id) {
        requireActive(id);
        return displayName(id);
    }

    void select(String id) {
        requireActive(id);
        prefs.edit().putString(CURRENT, id).apply();
    }

    private static boolean space(int cp) {
        return Character.isWhitespace(cp) || Character.isSpaceChar(cp);
    }

    private static boolean invalid(int cp) {
        int type = Character.getType(cp);
        return type == Character.CONTROL || type == Character.FORMAT ||
            type == Character.SURROGATE || type == Character.LINE_SEPARATOR ||
            type == Character.PARAGRAPH_SEPARATOR;
    }

    private String validatedLabel(String label, String except) {
        if (label == null) throw new IllegalArgumentException("请输入账号备注。");
        int first = -1, last = 0;
        for (int i = 0; i < label.length();) {
            int cp = label.codePointAt(i);
            if (invalid(cp)) throw new IllegalArgumentException("备注不能包含换行、控制符或隐藏字符。");
            int next = i + Character.charCount(cp);
            if (!space(cp)) {
                if (first < 0) first = i;
                last = next;
            }
            i = next;
        }
        if (first < 0) throw new IllegalArgumentException("请输入账号备注。");
        String value = Normalizer.normalize(label.substring(first, last), Normalizer.Form.NFC);
        if (value.codePointCount(0, value.length()) > 16)
            throw new IllegalArgumentException("账号备注最多 16 个字符。");
        String comparable = Normalizer.normalize(value, Normalizer.Form.NFKC);
        for (String id : ids()) {
            if (!id.equals(except) && comparable.equalsIgnoreCase(
                    Normalizer.normalize(displayName(id), Normalizer.Form.NFKC)))
                throw new IllegalArgumentException("这个备注已在使用，请换一个。");
        }
        return value;
    }

    String add(String label) {
        String value = validatedLabel(label, null);
        String id = "jd_" + UUID.randomUUID().toString().replace("-", "");
        List<String> active = index(ACTIVE);
        active.add(id);
        prefs.edit().putString(ACTIVE, String.join(" ", active)).putString(NAME + id, value)
            .putString(CURRENT, id).apply();
        return id;
    }

    void rename(String id, String label) {
        requireActive(id);
        String value = validatedLabel(label, id);
        prefs.edit().putString(NAME + id, value).apply();
    }

    void remove(String id) {
        if (DEFAULT.equals(id)) throw new IllegalArgumentException("默认账号不能删除，可清除其登录数据。");
        requireActive(id);
        List<String> active = index(ACTIVE), retired = pending();
        active.remove(id);
        retired.add(id);
        SharedPreferences.Editor edit = prefs.edit().putString(ACTIVE, String.join(" ", active))
            .putString(PENDING, String.join(" ", retired)).remove(NAME + id).remove(BINDING + id);
        if (id.equals(current())) edit.putString(CURRENT, DEFAULT);
        edit.apply();
    }

    void purged(String id) {
        List<String> retired = pending();
        if (!retired.remove(id)) throw new IllegalArgumentException("该账号不在待清理列表中。");
        // A stale active index must never resurrect a deleted browser profile.
        List<String> active = index(ACTIVE);
        active.remove(id);
        prefs.edit().putString(PENDING, String.join(" ", retired))
            .putString(ACTIVE, String.join(" ", active)).remove(NAME + id).remove(BINDING + id).apply();
    }

    private static void checkAccount(String account) {
        if (account == null || account.isEmpty() || account.length() > 8192 ||
                account.codePoints().anyMatch(AccountBook::invalid) ||
                account.codePoints().allMatch(AccountBook::space))
            throw new IllegalArgumentException("未收到有效的游戏账号，请重新授权。");
    }

    // Each binding has its own salt. The resulting digest can only be used
    // for local comparison; it is never submitted as a login credential.
    private static String fingerprint(String id, String salt, String account) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            digest.update((id + ":" + salt + ":").getBytes(StandardCharsets.UTF_8));
            return salt + ":" + Base64.getUrlEncoder().withoutPadding()
                .encodeToString(digest.digest(account.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("设备不支持账号核对。", e);
        }
    }

    boolean bound(String id) {
        requireActive(id);
        return prefs.contains(BINDING + id);
    }

    boolean matches(String id, String account) {
        requireActive(id);
        checkAccount(account);
        String stored = prefs.getString(BINDING + id, null);
        if (stored == null) return true;
        int colon = stored.indexOf(':');
        if (colon != 36) return false;
        String actual = fingerprint(id, stored.substring(0, colon), account);
        return MessageDigest.isEqual(stored.getBytes(StandardCharsets.UTF_8),
            actual.getBytes(StandardCharsets.UTF_8));
    }

    void bind(String id, String account) {
        if (!matches(id, account))
            throw new IllegalArgumentException("登录的账号与此备注已绑定的账号不同，请切换账号或清除登录数据。");
        if (!bound(id)) {
            String value = fingerprint(id, UUID.randomUUID().toString(), account);
            prefs.edit().putString(BINDING + id, value).apply();
        }
    }

    void forget(String id) {
        requireActive(id);
        prefs.edit().remove(BINDING + id).apply();
    }
}
