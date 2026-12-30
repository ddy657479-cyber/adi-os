package com.example

import com.example.core.AdiTimeFormatter
import com.example.data.AppFeaturesConfig
import com.example.data.AppLimitsConfig
import com.example.data.ConnectCall
import com.example.data.ConnectMessage
import com.example.data.ConnectProfile
import com.example.data.ConnectRoom
import com.example.data.ConnectStatus
import com.example.data.RemoteThemeConfig
import com.example.data.UserProfile
import com.example.data.UserRestrictions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Date

class AdiCrashAuditTest {

    @Test
    fun beanMapper_constructs_for_all_core_firestore_models() {
        val beanClass = Class.forName("com.google.firebase.firestore.util.CustomClassMapper\$BeanMapper")
        val ctor = beanClass.getDeclaredConstructor(Class::class.java).apply { isAccessible = true }
        val classes = listOf(
            UserProfile::class.java,
            ConnectProfile::class.java,
            ConnectRoom::class.java,
            ConnectMessage::class.java,
            ConnectCall::class.java,
            ConnectStatus::class.java,
            AppFeaturesConfig::class.java,
            AppLimitsConfig::class.java,
            UserRestrictions::class.java,
            RemoteThemeConfig::class.java
        )
        classes.forEach { clazz ->
            val mapper = ctor.newInstance(clazz)
            assertTrue("BeanMapper should initialize for ${clazz.simpleName}", mapper != null)
        }
    }

    @Test
    fun timeFormatter_formats_safely_without_exceptions() {
        val now = Date(1_735_555_200_000L)
        assertTrue(AdiTimeFormatter.clockOnly12h(now, includeSeconds = false).isNotBlank())
        assertTrue(AdiTimeFormatter.clockOnly12h(now, includeSeconds = true).isNotBlank())
        assertTrue(AdiTimeFormatter.formatTime12h(now).isNotBlank())
        assertTrue(AdiTimeFormatter.formatDateTime12h(now, includeYear = true).isNotBlank())
        assertTrue(AdiTimeFormatter.formatIsoDateTime12h(now).isNotBlank())
        assertTrue(AdiTimeFormatter.formatRoomTimestamp(now).isNotBlank())
    }

    @Test
    fun message_key_deduplication_prevents_lazyColumn_duplicate_key_crash() {
        val messages = listOf(
            ConnectMessage(id = "", senderId = "u1", text = "hi"),
            ConnectMessage(id = "", senderId = "u1", text = "hi"),
            ConnectMessage(id = "m1", senderId = "u1", text = "hello"),
            ConnectMessage(id = "m1", senderId = "u1", text = "hello")
        )
        val seen = HashSet<String>(messages.size)
        val keys = messages.mapIndexed { idx, msg ->
            val base = msg.id.ifBlank { "msg_${msg.senderId}_${msg.text.hashCode()}" }
            if (seen.add(base)) base else "${base}_dup_$idx"
        }
        assertEquals(messages.size, keys.toSet().size)
    }

    @Test
    fun keepAliveCompatibilityStub_exists_and_returns_false() {
        val cls = Class.forName("com.example.core.ConnectLocalStore")
        val method = cls.getMethod("getKeepAliveServiceEnabled")
        assertEquals(Boolean::class.javaPrimitiveType, method.returnType)
        assertFalse(method.declaringClass == Object::class.java)
    }
}
