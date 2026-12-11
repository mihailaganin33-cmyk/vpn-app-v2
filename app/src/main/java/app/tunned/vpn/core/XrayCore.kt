package app.tunned.vpn.core

import android.content.Context
import app.tunned.vpn.data.Store
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Proxy

/**
 * Обёртка над libv2ray.aar (Xray-core через gomobile, https://github.com/2dust/AndroidLibXrayLite).
 * Вызовы идут через reflection: проект собирается и без .aar, а при несовпадении версии API
 * приложение покажет, каких методов не хватает, вместо падения.
 */
object XrayCore {
    private var controller: Any? = null
    private var ready = false

    private fun cls(name: String): Class<*> = try {
        Class.forName("libv2ray.$name")
    } catch (e: ClassNotFoundException) {
        throw IllegalStateException("Ядро Xray не найдено: положите libv2ray.aar в app/libs и пересоберите (см. README)")
    }

    private fun method(c: Class<*>, name: String) =
        c.methods.firstOrNull { it.name.equals(name, ignoreCase = true) }
            ?: throw IllegalStateException(
                "libv2ray: нет метода $name. Доступно: " + c.methods.map { it.name }.distinct().sorted().joinToString()
            )

    fun start(ctx: Context, config: String, tunFd: Int) {
        try {
            val main = cls("Libv2ray")
            if (!ready) {
                method(main, "initCoreEnv").invoke(null, GeoFiles.dir(ctx).absolutePath, Store.hwid())
                ready = true
            }
            val handlerCls = cls("CoreCallbackHandler")
            val handler = Proxy.newProxyInstance(handlerCls.classLoader, arrayOf(handlerCls)) { _, m, _ ->
                when (m.name) {
                    "hashCode" -> 0
                    "equals" -> false
                    "toString" -> "CoreCallback"
                    else -> if (m.returnType == java.lang.Long.TYPE) 0L else null
                }
            }
            val ctrl = method(main, "newCoreController").invoke(null, handler)
                ?: throw IllegalStateException("libv2ray: newCoreController вернул null")
            val startLoop = method(cls("CoreController"), "startLoop")
            if (startLoop.parameterCount >= 2) startLoop.invoke(ctrl, config, tunFd) else startLoop.invoke(ctrl, config)
            controller = ctrl
        } catch (e: InvocationTargetException) {
            throw IllegalStateException(e.targetException?.message ?: e.targetException?.toString() ?: "ошибка ядра")
        }
    }

    fun stop() {
        val c = controller ?: return
        controller = null
        runCatching { method(cls("CoreController"), "stopLoop").invoke(c) }
    }
}
