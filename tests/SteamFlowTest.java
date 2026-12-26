package net.jiangdu.sgs;
import java.nio.charset.StandardCharsets;
public class SteamFlowTest {
    private static String query(SteamFlow a) {
        return "#state="+a.url().split("state=")[1]+"&access_token=abcdefghi%2B%2F%3D&steamid=12345678901234567&expires_in=3600";
    }
    private static void reject(SteamFlow s,String url,long now) throws Exception {
        try { s.consume(url,now); throw new AssertionError(); }
        catch (IllegalArgumentException expected) { }
    }
    public static void main(String[] args) throws Exception {
        SteamFlow a=new SteamFlow(100);
        assert SteamFlow.steam(a.url());
        assert !SteamFlow.steam("http://store.steampowered.com/");
        assert !SteamFlow.steam("https://store.steampowered.com@phish.test");
        assert !SteamFlow.steam("https://login.steampowered.com.fake.org");
        String url=SteamFlow.CALLBACK+query(a);
        assert a.consume(url,101).equals("abcdefghi+/=");
        reject(a,url,102);
        SteamFlow b=new SteamFlow(500);
        reject(b,url,501);
        SteamFlow c=new SteamFlow(500);
        reject(c,SteamFlow.CALLBACK+query(c),721000);
        SteamFlow d=new SteamFlow(500);
        reject(d,SteamFlow.CALLBACK+"?state=123"+query(d),510);
        SteamFlow e=new SteamFlow(500);
        reject(e,SteamFlow.CALLBACK+".php"+query(e),510);
        SteamFlow f=new SteamFlow(500);
        reject(f,SteamFlow.CALLBACK+query(f)+"&error=DENIED",510);
        SteamFlow g=new SteamFlow(500);
        assert g.consume(SteamFlow.CALLBACK+query(g).replace('#','?'),750).equals("abcdefghi+/=");
        for (String missing : new String[] {null, "", " "}) {
            try {
                SteamFlow.form("example-token", 123, missing);
                throw new AssertionError("missing channel parameter must fail");
            } catch (IllegalArgumentException expected) { }
        }
        assert new String(SteamFlow.form("abcdefghi+/=",123,"offline-test"),StandardCharsets.UTF_8)
            .matches("access_token=abcdefghi%2B%2F%3D&timestamp=123&sign=[a-f0-9]{32}");
        System.out.println("SteamFlowTest: OK");
    }
}
