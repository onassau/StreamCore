package nl.streamcore

import android.app.Application

class StreamCoreApp:Application(){
    override fun onCreate(){super.onCreate();DemoProvider.attach(this)}
}
