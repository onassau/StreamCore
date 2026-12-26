package nl.streamcore

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.util.Locale

@Composable internal fun MetadataFilterControls(choice:MetadataFilterChoice,onApply:(MetadataFilterChoice)->Unit){
    var open by rememberSaveable{mutableStateOf(false)}
    OutlinedButton(onClick={open=true},modifier=Modifier.fillMaxWidth()){
        Text(if(choice.active())tr("Metadatafilters · actief") else tr("Metadatafilters"))
    }
    if(!open)return
    var genre by rememberSaveable{mutableStateOf(choice.genre)}
    var rating by rememberSaveable{mutableStateOf(choice.minRating?.toString().orEmpty())}
    var votes by rememberSaveable{mutableStateOf(choice.minVotes?.toString().orEmpty())}
    var low by rememberSaveable{mutableStateOf(choice.minRuntime?.toString().orEmpty())}
    var high by rememberSaveable{mutableStateOf(choice.maxRuntime?.toString().orEmpty())}
    var language by rememberSaveable{mutableStateOf(choice.language)}
    var certification by rememberSaveable{mutableStateOf(choice.certification)}
    var region by rememberSaveable{mutableStateOf(choice.region)}
    val lang=language.trim().split("-",limit=2).let{parts->
        parts.first().lowercase(Locale.ROOT)+(parts.getOrNull(1)?.let{"-"+it.uppercase(Locale.ROOT)} ?: "")
    }
    val draft=MetadataFilterChoice(genre.trim(),rating.replace(',','.').toDoubleOrNull(),votes.toIntOrNull(),
        low.toIntOrNull(),high.toIntOrNull(),lang,certification.trim(),region.trim().uppercase(Locale.ROOT))
    val valid=draft.valid() && (rating.isBlank() || draft.minRating!=null) && (votes.isBlank() || draft.minVotes!=null) &&
        (low.isBlank() || draft.minRuntime!=null) && (high.isBlank() || draft.maxRuntime!=null)
    AlertDialog(onDismissRequest={open=false},title={Text(tr("Metadatafilters"))},text={
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text(tr("Alle ingevulde filters gelden tegelijk. Alleen lokaal bekende, goedgekeurde metadata in je gekozen metadatataal telt mee. Ook laatst bekende (verouderde) waarden kunnen meetellen."),style=MaterialTheme.typography.bodySmall)
            OutlinedTextField(genre,{genre=it.take(60)},Modifier.fillMaxWidth(),label={Text(tr("Genre (exact)"))},singleLine=true)
            Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
                OutlinedTextField(rating,{rating=it.take(5)},Modifier.weight(1f),label={Text(tr("Min. score /10"))},singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal))
                OutlinedTextField(votes,{votes=it.filter(Char::isDigit).take(10)},Modifier.weight(1f),label={Text(tr("Min. stemmen"))},singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number))
            }
            Text(tr("Speelduur (minuten)"))
            Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
                OutlinedTextField(low,{low=it.filter(Char::isDigit).take(4)},Modifier.weight(1f),label={Text(tr("Vanaf"))},singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number))
                OutlinedTextField(high,{high=it.filter(Char::isDigit).take(4)},Modifier.weight(1f),label={Text(tr("Tot"))},singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number))
            }
            OutlinedTextField(language,{language=it.take(6)},Modifier.fillMaxWidth(),label={Text(tr("Originele taal (bv. en, nl)"))},singleLine=true)
            Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
                OutlinedTextField(certification,{certification=it.take(24)},Modifier.weight(1f),label={Text(tr("Classificatie"))},singleLine=true)
                OutlinedTextField(region,{region=it.take(2)},Modifier.weight(1f),label={Text(tr("Regio (NL)"))},singleLine=true)
            }
            Text(tr("Classificaties verschillen per land; voer code én regio in. Laat een veld leeg om er niet op te filteren."),style=MaterialTheme.typography.bodySmall)
            if(!valid)Text(tr("Controleer score 0–10, stemmen, speelduur 1–1440, taalcode en classificatie/regio."),color=MaterialTheme.colorScheme.error)
            TextButton(onClick={onApply(MetadataFilterChoice());open=false}){Text(tr("Metadatafilters wissen"))}
        }
    },confirmButton={TextButton(enabled=valid,onClick={onApply(draft);open=false}){Text(tr("Toepassen"))}},
        dismissButton={TextButton(onClick={open=false}){Text(tr("Annuleren"))}})
}
