package net.jiangdu.sgs;

import android.webkit.CookieManager;
import android.webkit.WebStorage;
import android.webkit.WebView;
import androidx.webkit.Profile;
import androidx.webkit.ProfileStore;
import androidx.webkit.WebViewCompat;
import androidx.webkit.WebViewFeature;

final class Profiles {
    static boolean supported(){
        try { return WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE); }
        catch(RuntimeException | LinkageError e){ return false; }
    }

    // The default profile belongs to versions prior to 1.2. Never attach an
    // unsupported named slot to it, even temporarily.
    static CookieManager attach(WebView web,String id) {
        if (AccountBook.DEFAULT.equals(id)) return CookieManager.getInstance();
        if (!supported()) throw new UnsupportedOperationException();
        WebViewCompat.setProfile(web,id);
        Profile profile=WebViewCompat.getProfile(web);
        if (!id.equals(profile.getName())) throw new IllegalStateException();
        return profile.getCookieManager();
    }
    static CookieManager clearSites(String id) {
        if(AccountBook.DEFAULT.equals(id)) {
            WebStorage.getInstance().deleteAllData();
            return CookieManager.getInstance();
        }
        if(!supported()) throw new UnsupportedOperationException();
        Profile p=ProfileStore.getInstance().getProfile(id);
        if(p==null) return null;
        if(!id.equals(p.getName()))throw new IllegalStateException();
        p.getWebStorage().deleteAllData();
        return p.getCookieManager();
    }
    static void purge(AccountBook accounts) {
        if(accounts.pending().isEmpty() || !supported())return;
        for(String id:accounts.pending()){
            if(!id.startsWith("jd_") || accounts.ids().contains(id))continue;
            try {
                // False means the directory no longer exists. A loaded profile
                // may be locked until the next cold start; never reuse its ID.
                ProfileStore.getInstance().deleteProfile(id);
                accounts.purged(id);
            } catch(RuntimeException | LinkageError deferUntilColdStart){}
        }
    }
}
