package net.jiangdu.sgs;

import static org.junit.Assert.*;
import android.content.Context;
import android.content.ContextWrapper;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkInfo;
import android.os.Looper;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.LooperMode;
import org.robolectric.shadows.ShadowConnectivityManager;
import org.robolectric.shadows.ShadowNetwork;
import org.robolectric.shadows.ShadowNetworkCapabilities;
import org.robolectric.shadows.ShadowNetworkInfo;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35)
@LooperMode(LooperMode.Mode.PAUSED)
@SuppressWarnings("deprecation")
public class NetworkWatchTest {
    private final List<Boolean> events=new ArrayList<>();
    private NetworkWatch watch;
    private ShadowConnectivityManager shadow;
    private Network wifi;
    private NetworkCapabilities internet;

    @Before public void setup() {
        Context context=RuntimeEnvironment.getApplication();
        ConnectivityManager cm=context.getSystemService(ConnectivityManager.class);
        shadow=Shadows.shadowOf(cm);
        shadow.setActiveNetworkInfo(ShadowNetworkInfo.newInstance(NetworkInfo.DetailedState.CONNECTED,
            ConnectivityManager.TYPE_WIFI,0,true,NetworkInfo.State.CONNECTED));
        shadow.setDefaultNetworkActive(true);
        wifi=cm.getActiveNetwork();
        internet=ShadowNetworkCapabilities.newInstance();
        Shadows.shadowOf(internet).addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
        shadow.setNetworkCapabilities(wifi,internet);
        watch=new NetworkWatch(context,value->{
            assertSame(Looper.getMainLooper(),Looper.myLooper());
            events.add(value);
        });
    }

    @After public void done(){watch.stop();}
    private void advance(long ms){Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms));}
    private ConnectivityManager.NetworkCallback start(){
        watch.start();watch.start();
        assertEquals(1,shadow.getNetworkCallbacks().size());
        return shadow.getNetworkCallbacks().iterator().next();
    }

    @Test public void initialOfflineThenInternetWithoutValidation(){
        shadow.setDefaultNetworkActive(false);
        var cb=start();
        assertFalse(watch.online());
        advance(1);
        assertEquals(List.of(false),events);
        assertFalse(internet.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED));
        cb.onAvailable(wifi);cb.onCapabilitiesChanged(wifi,internet);
        advance(200);
        assertFalse(watch.online());
        cb.onCapabilitiesChanged(wifi,internet);
        advance(110);
        assertTrue(watch.online());
        assertEquals(List.of(false,true),events);
    }

    @Test public void ignoresRapidHandoverAndStaleEvents(){
        var cb=start();
        cb.onLost(wifi);advance(600);
        Network mobile=ShadowNetwork.newInstance(42);
        cb.onAvailable(mobile);cb.onCapabilitiesChanged(mobile,internet);
        cb.onLost(wifi);cb.onCapabilitiesChanged(wifi,ShadowNetworkCapabilities.newInstance());
        advance(1200);
        assertTrue(watch.online());assertTrue(events.isEmpty());
        cb.onLost(mobile);advance(950);
        assertFalse(watch.online());assertEquals(List.of(false),events);
    }

    @Test public void tracksCapabilityChangesWithoutRepeatingAlerts(){
        var cb=start();
        var localOnly=ShadowNetworkCapabilities.newInstance();
        cb.onCapabilitiesChanged(wifi,localOnly);advance(1000);
        cb.onCapabilitiesChanged(wifi,localOnly);advance(1000);
        cb.onCapabilitiesChanged(wifi,internet);advance(500);
        assertEquals(List.of(false,true),events);
    }

    @Test public void stopCancelsPendingEventsAndRejectsPreviousRegistration(){
        var old=start();old.onLost(wifi);
        watch.stop();watch.stop();advance(2000);
        assertTrue(shadow.getNetworkCallbacks().isEmpty());assertTrue(events.isEmpty());
        start();old.onLost(wifi);advance(2000);
        assertTrue(watch.online());assertTrue(events.isEmpty());
    }

    @Test public void refreshesSnapshotAfterForegroundReturn(){
        shadow.setDefaultNetworkActive(false);
        start();advance(1);watch.stop();
        shadow.setDefaultNetworkActive(true);start();advance(1);
        assertEquals(List.of(false,true),events);
    }

    @Test public void failedServiceLookupDoesNotBlockLogin(){
        Context denied=new ContextWrapper(RuntimeEnvironment.getApplication()){
            @Override public Object getSystemService(String name){throw new SecurityException();}
        };
        watch=new NetworkWatch(denied,events::add);
        watch.start();advance(1000);
        assertTrue(watch.online());assertTrue(events.isEmpty());
    }
}
