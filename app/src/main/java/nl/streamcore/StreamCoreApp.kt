package nl.streamcore

import android.app.Application

class StreamCoreApp:Application(){
    override fun onCreate(){super.onCreate();AppLanguage.attach(this);DemoProvider.attach(this)}
}
