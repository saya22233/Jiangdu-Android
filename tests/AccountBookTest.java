package net.jiangdu.sgs;

import static org.junit.Assert.*;
import android.content.Context;
import android.content.SharedPreferences;
import java.util.List;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

/** Local fixtures only. No WebView or network account is needed. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=35)
public class AccountBookTest {
    private Context context;
    private SharedPreferences prefs;
    private AccountBook book;

    @Before public void setup() {
        context = RuntimeEnvironment.getApplication();
        prefs = context.getSharedPreferences("jiangdu_accounts", Context.MODE_PRIVATE);
        prefs.edit().clear().commit();
        book = new AccountBook(context);
    }

    @Test public void labelsAndOrderSurviveRestarts() {
        assertEquals(List.of(AccountBook.DEFAULT), book.ids());
        assertEquals(AccountBook.DEFAULT, book.current());
        String a = book.add("　主号  "), b = book.add("备用");
        assertTrue(a.matches("jd_[0-9a-f]{32}"));
        assertEquals("主号", book.name(a));
        assertEquals(b, book.current());
        book.rename(a, " 家里 ");
        book.select(a);
        AccountBook next = new AccountBook(context);
        assertEquals(List.of(AccountBook.DEFAULT, a, b), next.ids());
        assertEquals(a, next.current());
        assertEquals("家里", next.name(a));
        next.ids().clear();
        assertEquals(3, next.ids().size());
    }

    @Test public void validationUsesCodePointsAndRejectsHiddenCharacters() {
        String a = book.add("Alpha");
        for (String bad : new String[]{null, "", "　\u00a0 ", "a\nb", "xy\t", "\u200b",
                "\u202ex", "y\u2028z", "alpha", " Ａlpha ", "默认账号", "🐉".repeat(17)}) {
            IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () -> book.add(bad));
            assertFalse(error.getMessage().isEmpty());
        }
        assertEquals(a, book.current());
        String b = book.add("🐉".repeat(16));
        assertThrows(IllegalArgumentException.class, () -> book.rename(b, "ALPHA"));
        assertEquals("🐉".repeat(16), book.name(b));
        book.rename(a, "ALPHA");
        assertEquals("ALPHA", book.name(a));
    }

    @Test public void bindingsAreLocalAndCannotBeOverwrittenByAnotherLogin() {
        String a = book.add("第一"), b = book.add("第二");
        String account = "fake-account-001";
        assertFalse(book.bound(a));
        assertTrue(book.matches(a, account));
        book.bind(a, account);
        book.bind(a, account);
        book.rename(a, "第一改名");
        assertFalse(prefs.getAll().toString().contains(account));
        AccountBook next = new AccountBook(context);
        assertTrue(next.bound(a));
        assertTrue(next.matches(a, account));
        assertFalse(next.matches(a, "fake-account-002"));
        assertThrows(IllegalArgumentException.class, () -> next.bind(a, "fake-account-002"));
        assertTrue(next.matches(a, account));
        assertFalse(next.bound(b));
        next.bind(b, "fake-account-002");
        next.forget(a);
        assertFalse(next.bound(a));
        assertTrue(next.bound(b));
        assertFalse(next.matches(b, account));
        assertThrows(IllegalArgumentException.class, () -> next.bind(a, "　 "));
        assertThrows(IllegalArgumentException.class, () -> next.matches(a, null));
    }

    @Test public void deletionRetiresIdsAndDoesNotAffectOtherProfiles() {
        String a = book.add("备用"), b = book.add("主号");
        book.bind(a, "fixture");
        book.remove(a);
        assertEquals(b, book.current());
        assertTrue(book.pending().contains(a));
        assertFalse(book.ids().contains(a));
        assertFalse(prefs.contains("binding." + a));
        assertThrows(IllegalArgumentException.class, () -> book.select(a));
        assertThrows(IllegalArgumentException.class, () -> book.bind(a,"fixture"));
        assertThrows(IllegalArgumentException.class, () -> book.remove(AccountBook.DEFAULT));
        assertThrows(IllegalArgumentException.class, () -> book.purged(b));
        book.remove(b);
        assertEquals(AccountBook.DEFAULT, book.current());
        AccountBook next = new AccountBook(context);
        assertEquals(List.of(a,b), next.pending());
        String replacement = next.add("备用");
        assertNotEquals(a, replacement);
        next.purged(a);
        assertEquals(List.of(b), book.pending());
        assertEquals(replacement, book.current());
    }

    @Test public void malformedIndexesNeverExposeDefaultToDeletion() {
        String a = book.add("本机");
        prefs.edit().putString("pending","Default unknown ../../test " + a).apply();
        assertEquals(List.of(a), book.pending());
        assertEquals(List.of(AccountBook.DEFAULT), book.ids());
        assertEquals(AccountBook.DEFAULT, book.current());
        assertThrows(IllegalArgumentException.class, () -> book.purged(AccountBook.DEFAULT));
        book.purged(a);
        assertEquals(List.of(AccountBook.DEFAULT), book.ids());
    }
}
