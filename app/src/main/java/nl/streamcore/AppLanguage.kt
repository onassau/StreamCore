package nl.streamcore

import android.content.Context
import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/** One language of the app itself. Metadata, audio and subtitles have their own settings. */
internal data class AppTongue(val code:String,val name:String,val flag:String)

/**
 * The texts in the code are Dutch and are also the keys. Every other language is one file in assets/i18n, so a
 * language is added or corrected in GitHub without touching the code. See docs/technical/app-language.md.
 */
internal object AppLanguage{
    const val SOURCE="nl"
    private data class Words(val code:String,val map:Map<String,String>)
    private var words by mutableStateOf(Words(SOURCE,emptyMap()))
    /** False until somebody chose: then the language stays Dutch, as it always was, and Android resources follow the system. */
    @Volatile var chosen=false
        private set
    val code get()=words.code
    val locale:Locale get()=Locale.forLanguageTag(words.code)
    private fun prefs(context:Context)=context.applicationContext.getSharedPreferences("app-language",Context.MODE_PRIVATE)
    private fun asset(context:Context,name:String)=context.applicationContext.assets.open("i18n/$name").bufferedReader().use{it.readText()}
    fun attach(context:Context){
        val saved=prefs(context).getString("code",null)
        chosen=saved!=null
        words=runCatching{load(context,saved ?: SOURCE)}.getOrDefault(Words(SOURCE,emptyMap()))
    }
    private fun load(context:Context,code:String)=Words(code,if(code==SOURCE)emptyMap() else dictionary(asset(context,"$code.json")))
    fun available(context:Context):List<AppTongue> =tongues(asset(context,"languages.json"))
    /** What the device suggests before a choice was made. */
    fun suggested(context:Context):String{
        val own=context.resources.configuration.locales[0]?.language
        return available(context).firstOrNull{it.code==own}?.code ?: "en"
    }
    fun choose(context:Context,code:String){
        require(available(context).any{it.code==code})
        val next=load(context,code)
        check(prefs(context).edit().putString("code",code).commit())
        chosen=true;words=next
    }
    fun text(source:String)=words.map[source] ?: source
    /** For texts that Android itself keeps as resources. A Configuration has a locale of its own, which is that of the device. */
    fun context(base:Context):Context=if(!chosen)base else base.createConfigurationContext(Configuration(base.resources.configuration).apply{setLocale(this@AppLanguage.locale)})
    fun tongues(json:String)=JSONArray(json).let{a->(0 until a.length()).map{a.getJSONObject(it)}}.map{AppTongue(it.getString("code"),it.getString("name"),it.getString("flag"))}
    fun dictionary(json:String):Map<String,String> =JSONObject(json).getJSONObject("texts").let{t->t.keys().asSequence().associateWith(t::getString)}
}
/** The text in the language of the app. {0}, {1}… are filled in with [args], in the order that suits that language. */
internal fun tr(text:String,vararg args:Any?):String{
    val found=AppLanguage.text(text)
    if(args.isEmpty())return found
    val out=StringBuilder(found.length+16);var i=0
    while(i<found.length){
        val end=if(found[i]=='{')found.indexOf('}',i) else -1
        val n=if(end>i)found.substring(i+1,end).toIntOrNull() else null
        if(n!=null && n in args.indices){out.append(args[n]);i=end+1}else{out.append(found[i]);i++}
    }
    return out.toString()
}
@Composable internal fun trResource(id:Int,vararg args:Any):String=AppLanguage.context(LocalContext.current).getString(id,*args)
@Composable internal fun trPlural(id:Int,count:Int,vararg args:Any):String=AppLanguage.context(LocalContext.current).resources.getQuantityString(id,count,*args)
