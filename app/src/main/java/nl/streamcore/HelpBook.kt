package nl.streamcore

import android.content.Context
import org.json.JSONObject

internal data class HelpStep(val title:String,val text:String,val seconds:Int?=null)
/** [parts]: null shows the parts that are on screen by themselves; a list names them, and an empty one leaves them out. */
internal data class HelpTopic(val id:String,val steps:List<HelpStep>,val parts:List<String>?=null)
/** One stop of the guided tour: [screen] is opened first, then [topic] is lit. */
internal data class TourStep(val screen:String?,val topic:String?,val step:HelpStep)
/** All help of one language. Written as JSON in assets/help, so it changes in GitHub without touching the code. */
internal data class HelpBook(val topics:Map<String,HelpTopic>,val tour:List<TourStep>){
    companion object{
        const val MAX_STEPS=8
        private fun step(o:JSONObject)=HelpStep(o.getString("title"),o.getString("text"),o.optInt("seconds",0).takeIf{it in 2..30})
        fun parse(json:String):HelpBook{
            val root=JSONObject(json);val topics=root.getJSONObject("topics");val tour=root.getJSONArray("tour")
            return HelpBook(topics.keys().asSequence().associateWith{id->
                val t=topics.getJSONObject(id);val steps=t.getJSONArray("steps");val parts=t.optJSONArray("parts")
                HelpTopic(id,(0 until steps.length()).map{step(steps.getJSONObject(it))},parts?.let{p->(0 until p.length()).map{p.getString(it)}})
            },(0 until tour.length()).map{tour.getJSONObject(it)}.map{TourStep(it.optString("screen").ifBlank{null},it.optString("topic").ifBlank{null},step(it))})
        }
        /** Dutch is always complete; another language may lag behind for a moment. */
        fun load(context:Context,code:String=AppLanguage.code):HelpBook=runCatching{parse(asset(context,code))}.getOrElse{parse(asset(context,AppLanguage.SOURCE))}
        private fun asset(context:Context,code:String)=context.applicationContext.assets.open("help/$code.json").bufferedReader().use{it.readText()}
    }
}
/** What is on screen, reduced to what the order of an explanation needs. */
internal data class HelpSpot(val topic:String,val top:Float,val left:Float)
/** Large first: the topic itself, then its parts from top to bottom. Parts that repeat, such as posters, are explained once. */
internal fun helpStory(book:HelpBook,topic:HelpTopic,parts:List<HelpSpot>):List<Pair<HelpStep,HelpSpot?>>{
    val listed=topic.parts
    val chosen=parts.filter{it.topic!=topic.id && it.topic in book.topics && (listed==null || it.topic in listed)}
        .sortedWith(compareBy<HelpSpot>{(it.top/24f).toInt()}.thenBy{it.left}).distinctBy{it.topic}
    return (topic.steps.map{it to null}+chosen.flatMap{spot->book.topics.getValue(spot.topic).steps.take(1).map{it to spot}}).take(HelpBook.MAX_STEPS)
}
/** Enough time to read at ease; holding the screen stops the clock. */
internal fun helpMillis(step:HelpStep):Int=step.seconds?.times(1000) ?: (2200+(step.title.length+step.text.length)*52).coerceIn(4000,12000)
