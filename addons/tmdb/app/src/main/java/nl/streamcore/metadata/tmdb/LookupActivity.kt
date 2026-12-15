package nl.streamcore.metadata.tmdb

import android.app.Activity
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Review-only companion shell. The transport is implemented and tested separately.
 * No token collection, API calls or external metadata are enabled until the owner
 * reviews the actual API terms and supplies an approved attribution asset.
 */
class LookupActivity:Activity(){
    override fun onCreate(savedInstanceState:Bundle?){
        super.onCreate(savedInstanceState)
        setResult(RESULT_CANCELED)
        val q=runCatching{
            require(intent.action=="nl.streamcore.action.METADATA_LOOKUP" && intent.getIntExtra("version",0)==1)
            require(intent.getStringExtra("nonce").orEmpty().matches(Regex("[a-fA-F0-9-]{36}")))
            Lookup(intent.getStringExtra("title").orEmpty(),intent.getStringExtra("kind").orEmpty(),
                intent.getIntExtra("year",0).takeIf{it!=0},intent.getStringExtra("language").orEmpty()).also{require(it.valid())}
        }.getOrNull()
        if(q==null){finish();return}
        val column=LinearLayout(this).apply{
            orientation=LinearLayout.VERTICAL
            val pad=(24*resources.displayMetrics.density).toInt()
            setPadding(pad,pad,pad,pad)
        }
        fun label(value:String)=TextView(this).apply{text=value;textSize=16f}
        column.addView(label("StreamCore Metadata — review build"))
        column.addView(label(q.title))
        column.addView(label("TMDB access is not enabled. API terms and approved attribution must be completed before activation. No request has been sent."))
        column.addView(Button(this).apply{text="Sluiten";setOnClickListener{finish()}})
        setContentView(column)
    }
}
