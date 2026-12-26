package nl.streamcore

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Where a new installation is. Kept on disk, so a stop halfway continues at the same point. */
internal enum class FirstRunStage{WELCOME,TOUR,SETUP,DONE}
internal object FirstRun{
    const val PREFS="first-run"
    var stage by mutableStateOf(FirstRunStage.DONE)
        private set
    private fun prefs(context:Context)=context.applicationContext.getSharedPreferences(PREFS,Context.MODE_PRIVATE)
    /** Only a new installation is welcomed. Whoever already used the app keeps it exactly as it was. */
    fun attach(context:Context){
        val saved=prefs(context).getString("stage",null)
        stage=if(saved!=null)FirstRunStage.entries.firstOrNull{it.name==saved} ?: FirstRunStage.DONE
            else (if(fresh(context))FirstRunStage.WELCOME else FirstRunStage.DONE).also{prefs(context).edit().putString("stage",it.name).apply()}
    }
    private fun fresh(context:Context)=runCatching{
        val info=context.packageManager.getPackageInfo(context.packageName,0)
        info.firstInstallTime==info.lastUpdateTime && context.getSharedPreferences("local_profiles",Context.MODE_PRIVATE).all.isEmpty() &&
            !java.io.File(context.noBackupFilesDir,"streamcore/sources").exists()
    }.getOrDefault(false)
    fun move(context:Context,next:FirstRunStage){check(prefs(context).edit().putString("stage",next.name).commit());stage=next}
}

/** Ready-made sets of settings, one file each in assets/presets and in the format of an exported file. */
internal enum class SetupPreset(val file:String){AUTOMATIC("automatic"),BARE("bare")}
internal object SetupPresets{
    fun read(context:Context,file:String)=context.applicationContext.assets.open("presets/$file.json").bufferedReader().use{it.readText()}
    fun apply(context:Context,preset:SetupPreset)=PortableSettings.import(context,read(context,preset.file))
    /** Metadata, audio and subtitles that suit the language of the app. Everything stays adjustable by itself. */
    fun language(context:Context,code:String){
        val file="language-$code.json"
        if(file in context.applicationContext.assets.list("presets").orEmpty())PortableSettings.import(context,read(context,"language-$code"))
    }
}
