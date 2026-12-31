package dev.jotnar.materialisland

import android.app.Notification
import android.os.Process
import android.service.notification.StatusBarNotification
import dev.jotnar.materialisland.core.NotificationParser
import dev.jotnar.materialisland.data.IslandSettings
import dev.jotnar.materialisland.model.IslandItem
import dev.jotnar.materialisland.model.Kind
import dev.jotnar.materialisland.model.LockVisibility
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** API 35: emular la 36 pide JDK 21 y el proyecto compila con el 17. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NotificationParserTest {
    private val context get() = RuntimeEnvironment.getApplication()

    private fun notification(title: String, text: String, category: String? = null, setup: Notification.Builder.() -> Unit = {}) =
        Notification.Builder(context, "test").setContentTitle(title).setContentText(text).setCategory(category).apply(setup).build()

    @Suppress("DEPRECATION")
    private fun parse(n: Notification, s: IslandSettings = IslandSettings()) = NotificationParser.parse(
        context,
        StatusBarNotification("com.example.chat", "com.example.chat", 1, null, 10000, 1, 0, n, Process.myUserHandle(), 1000),
        s,
        canPeek = true,
    )

    private fun item(n: Notification): IslandItem = when (val r = parse(n)) {
        is NotificationParser.Result.Live -> r.item
        is NotificationParser.Result.Peek -> r.item
        NotificationParser.Result.Ignore -> error("Se ignoró la notificación")
    }

    private val message = Notification.CATEGORY_MESSAGE

    @Test fun messageIsAPeekThatHidesItsTextWhenLocked() {
        val r = parse(notification("Alex", "See you at 8", message))
        assertTrue(r is NotificationParser.Result.Peek)
        val item = (r as NotificationParser.Result.Peek).item
        assertEquals(Kind.NOTIFICATION, item.kind)
        assertEquals("Alex", item.title)
        assertEquals(LockVisibility.PRIVATE, item.lock)
        assertEquals("New message", item.publicText)
    }

    @Test fun visibilityDeclaredByTheAppWins() {
        fun lock(visibility: Int) = item(notification("Alex", "Hi", message) { setVisibility(visibility) }).lock
        assertEquals(LockVisibility.SECRET, lock(Notification.VISIBILITY_SECRET))
        assertEquals(LockVisibility.SHOW, lock(Notification.VISIBILITY_PUBLIC))
    }

    @Test fun publicVersionIsWhatShowsWhenLocked() {
        val item = item(notification("Alex", "Hi", message) { setPublicVersion(notification("Chat", "1 message")) })
        assertEquals("Chat", item.publicTitle)
        assertEquals("1 message", item.publicText)
    }

    @Test fun verificationCode() {
        val item = item(notification("Bank", "Your code is 482913"))
        assertEquals(Kind.OTP, item.kind)
        assertEquals("482913", item.otp)
        assertEquals(LockVisibility.PRIVATE, item.lock)
    }

    @Test fun callStaysLiveAndShowsWhenLocked() {
        val r = parse(notification("Mom", "Incoming", Notification.CATEGORY_CALL) { setOngoing(true) })
        assertTrue(r is NotificationParser.Result.Live)
        val item = (r as NotificationParser.Result.Live).item
        assertEquals(Kind.CALL, item.kind)
        assertEquals("Mom", item.title)
        assertEquals(LockVisibility.SHOW, item.lock)
    }

    @Test fun blockedAppsAndGroupSummariesAreIgnored() {
        val n = notification("Alex", "Hi", message)
        assertEquals(NotificationParser.Result.Ignore, parse(n, IslandSettings(blockedApps = setOf("com.example.chat"))))
        val summary = notification("Alex", "Hi", message) { setGroup("g"); setGroupSummary(true) }
        assertEquals(NotificationParser.Result.Ignore, parse(summary))
    }

    @Test fun otpPicksTheNumberNextToTheKeyword() {
        assertEquals("839201", NotificationParser.extractOtp("Card 4455, your code is 839201"))
        assertEquals("482913", NotificationParser.extractOtp("Your verification code is 482913"))
        assertEquals("482913", NotificationParser.extractOtp("482913 is your Google verification code"))
        assertEquals("123456", NotificationParser.extractOtp("Tu código de acceso es 123 456. No lo compartas."))
        assertEquals("7731", NotificationParser.extractOtp("Use 7731 as your login PIN"))
    }

    @Test fun otpIgnoresOrderAndCardNumbers() {
        assertEquals(null, NotificationParser.extractOtp("Order 48213 shipped. Discount code SAVE10"))
        assertEquals(null, NotificationParser.extractOtp("Pedido #55102 en camino. Usa el código VERANO"))
        assertEquals(null, NotificationParser.extractOtp("Your code expires in 2026"))
    }
}
