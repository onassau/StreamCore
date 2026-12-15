package nl.streamcore

import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A trailer request carries only the approved descriptive title, never a returned URL or ID. */
internal fun metadataTrailerIntent(q:MetadataQuery,trailer:MetadataTrailer):Intent{
    require(q.valid() && trailer.valid())
    return Intent(MetadataProtocol.TRAILER_ACTION)
        .putExtra("version",MetadataProtocol.VERSION).putExtra("title",q.title)
        .putExtra("kind",q.kind).putExtra("year",q.year ?: 0)
        .putExtra("language",q.language).putExtra("trailerTitle",trailer.title)
}
@Composable internal fun ExtendedMetadataPreview(e:MetadataExtended?){
    if(e==null)return
    val summary=buildList{
        if(e.cast.isNotEmpty())add("${e.cast.size} cast")
        if(e.crew.isNotEmpty())add("${e.crew.size} crew")
        if(e.companies.isNotEmpty())add("${e.companies.size} productiebedrijven")
        if(e.related.isNotEmpty())add("${e.related.size} gerelateerde titels")
        if(e.trailers.isNotEmpty())add("${e.trailers.size} trailers")
        if(e.identifiers.isNotEmpty())add("${e.identifiers.size} externe referenties")
    }
    if(summary.isNotEmpty())Text(summary.joinToString(" · "),style=MaterialTheme.typography.bodySmall)
}

@Composable internal fun ExtendedMetadataSection(media:Media,record:MetadataRecord,language:String,vm:MainModel,onClose:()->Unit){
    val e=record.extended ?: return
    val context=LocalContext.current
    val enabled=vm.sources.filter{it.enabled}
    val ids=enabled.map{it.id}
    var related by remember(record){mutableStateOf<MetadataRelated?>(null)}
    var matches by remember(record,related,ids){mutableStateOf<List<Media>?>(null)}
    var failed by remember(record,related,ids){mutableStateOf(false)}
    var trailer by remember(record){mutableStateOf<MetadataTrailer?>(null)}
    var notice by remember(record){mutableStateOf<String?>(null)}
    LaunchedEffect(related,ids,vm.counts){
        val selected=related ?: return@LaunchedEffect
        matches=null;failed=false
        try{
            matches=withContext(Dispatchers.IO){
                if(ids.isEmpty())emptyList()
                else vm.dao.detailCandidates(ids,selected.kind,SearchNormalizer.normalize(selected.title))
                    .mapNotNull{row->runCatching{vm.engine.crypto.media(row)}.getOrNull()}
                    .filter{m->
                        val year=catalogReleaseYear(m.kind.name,m.title,m.releaseDate)
                        !(m.source==media.source && m.id==media.id) &&
                            (m.kind==MediaKind.SERIES || m.url.isNotBlank()) &&
                            (selected.year==null || year==null || selected.year==year)
                    }
            }
        }catch(ex:CancellationException){throw ex}
        catch(_:Exception){failed=true}
    }
    if(e.cast.isNotEmpty()){
        HorizontalDivider()
        Text("Cast",style=MaterialTheme.typography.titleMedium)
        e.cast.forEach{Text(it.name+(if(it.role.isBlank())"" else " · "+it.role),style=MaterialTheme.typography.bodyMedium)}
    }
    if(e.crew.isNotEmpty()){
        Text("Crew",style=MaterialTheme.typography.titleMedium)
        e.crew.forEach{Text(it.name+if(it.role.isBlank())"" else " · "+it.role,style=MaterialTheme.typography.bodyMedium)}
    }
    if(e.companies.isNotEmpty()){
        Text("Productiebedrijven",style=MaterialTheme.typography.titleMedium)
        Text(e.companies.joinToString(" · "))
    }
    if(e.identifiers.isNotEmpty()){
        Text("${e.identifiers.size} externe referenties lokaal opgeslagen.",style=MaterialTheme.typography.bodySmall)
    }
    if(e.trailers.isNotEmpty()){
        HorizontalDivider()
        Text("Trailers",style=MaterialTheme.typography.titleMedium)
        e.trailers.forEach{item->
            OutlinedButton(onClick={notice=null;trailer=item},modifier=Modifier.fillMaxWidth()){
                Text(item.title+ (item.language?.let{" · "+it} ?: ""))
            }
        }
        Text("Openen vereist een compatibele optionele app. Geen trailerlinks in Core.",style=MaterialTheme.typography.bodySmall)
    }
    if(e.related.isNotEmpty()){
        HorizontalDivider()
        Text("Gerelateerde titels",style=MaterialTheme.typography.titleMedium)
        Text("Zoek lokaal naar mogelijke versies; dit is geen bevestiging van beschikbaarheid.",style=MaterialTheme.typography.bodySmall)
        e.related.forEach{item->
            OutlinedButton(onClick={related=item},modifier=Modifier.fillMaxWidth()){
                Text(item.title+(item.year?.let{" ($it)"} ?: "")+" · "+(if(item.kind=="MOVIE")"Film" else "Serie"))
            }
        }
    }
    notice?.let{Text(it,style=MaterialTheme.typography.bodySmall)}
    related?.let{item->
        AlertDialog(onDismissRequest={related=null},title={Text("Lokale resultaten · "+item.title)},text={
            Column(Modifier.heightIn(max=340.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(6.dp)){
                Text("Maximaal 100 exacte titel-kandidaten. Controleer titel, jaar en bron zelf.",style=MaterialTheme.typography.bodySmall)
                when{
                    failed->Text("Lokale zoekopdracht mislukt.")
                    matches==null->LinearProgressIndicator(Modifier.fillMaxWidth())
                    matches!!.isEmpty()->Text("Geen lokale kandidaten gevonden.")
                    else->matches!!.forEach{m->
                        val name=enabled.find{it.id==m.source}?.name ?: return@forEach
                        val year=catalogReleaseYear(m.kind.name,m.title,m.releaseDate)
                        Text(m.title+" · "+(year?.toString() ?: "jaar onbekend")+" · "+name)
                        TextButton(onClick={related=null;onClose();vm.play(m)}){
                            Text(if(m.kind==MediaKind.SERIES)"Afleveringen openen" else "Afspelen")
                        }
                    }
                }
            }
        },confirmButton={TextButton(onClick={related=null}){Text("Sluiten")}})
    }
    trailer?.let{item->
        AlertDialog(onDismissRequest={trailer=null},title={Text("Trailer openen?")},text={
            Text("De titel, het jaar, mediatype, taal en trailernaam worden gedeeld met een app die je zelf kiest. Die app kan een externe dienst gebruiken.")
        },confirmButton={TextButton(onClick={
            trailer=null
            val q=MetadataQuery(record.title,record.kind,record.year,language)
            if(!q.valid()){notice="Ongeldige titelgegevens.";return@TextButton}
            val intent=metadataTrailerIntent(q,item)
            if(intent.resolveActivity(context.packageManager)==null){notice="Geen compatibele trailer-app geïnstalleerd.";return@TextButton}
            try{context.startActivity(Intent.createChooser(intent,"Kies trailer-app"))}
            catch(_:Exception){notice="Trailer-app kon niet worden geopend."}
        }){Text("Kies app")}},dismissButton={TextButton(onClick={trailer=null}){Text("Annuleren")}})
    }
}
