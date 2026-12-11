package app.tunned.vpn

import android.app.Application
import app.tunned.vpn.data.Store

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Store.init(this)
        app.tunned.vpn.data.Repo.startAutoUpdate()
    }
}
