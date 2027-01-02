package nl.streamcore

import android.content.Context
import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.paging.PagingSource
import kotlinx.coroutines.flow.Flow

// The order of the first two matters: SQLite takes the one that was made last when both fit. Reading a whole source must go
// along (source,kind,generation), which follows the rows as they are stored; along the titles it jumps through the file.
@Entity(tableName="catalog",primaryKeys=["source","generation","id"],indices=[Index(value=["source","kind","generation","identityTitle"]),Index(value=["source","kind","generation"]),Index(value=["kind","identityTitle"]),Index(value=["source","epgId"]),Index(value=["source","seriesId"]),Index(value=["streamKey"])])
data class CatalogRow(val source:String,val generation:String,val id:String,val kind:String,val title:String,val category:String,val epgId:String,val seriesId:String,val season:Int,val episode:Int,val hls:Boolean,val sealed:ByteArray,val providerOrder:Long?=null,val providerAdded:Long?=null,val releaseDate:Long?=null,@ColumnInfo(defaultValue="''") val normalizedTitle:String=SearchNormalizer.normalize(title),val releaseYear:Int?=catalogReleaseYear(kind,title,releaseDate),@ColumnInfo(defaultValue="''") val identityTitle:String=mediaIdentity(kind,title,releaseDate).key,val changeToken:String?=null,
    /** Which stream this is, whatever the account; empty when that cannot be told, null when nobody looked yet. See streamKey. */
    val streamKey:String?=null)

@Entity(tableName="catalog_seen",primaryKeys=["source","id"])
data class CatalogSeen(val source:String,val id:String,val firstSeen:Long?)

@Entity(tableName="active_catalog",primaryKeys=["source","kind"])
data class ActiveCatalog(val source:String,val kind:String,val generation:String,
    /** The label of the rows that an earlier account at the same provider already shows; see AccountCatalog. */
    val copies:String?=null,@ColumnInfo(defaultValue="0") val revision:Long=0)

@Entity(tableName="programmes",primaryKeys=["source","generation","id"],indices=[Index(value=["source","generation","channel","start"]),Index(value=["source","generation","end"])])
data class ProgrammeRow(val source:String,val generation:String,val id:String,val channel:String,val title:String,val start:Long,val end:Long,val sealed:ByteArray,@ColumnInfo(defaultValue="''") val normalizedTitle:String=SearchNormalizer.normalize(title))

@Entity(tableName="active_guide",primaryKeys=["source"])
data class ActiveGuide(val source:String,val generation:String)

@Entity(tableName="import_progress",primaryKeys=["source","kind"])
data class ImportProgress(val source:String,val kind:String,val count:Int,val phase:String,val message:String="",val updated:Long=System.currentTimeMillis())

@Entity(tableName="migrated_sources",primaryKeys=["source"])
data class MigratedSource(val source:String)

@Entity(tableName="favorites",primaryKeys=["id"])
data class FavoriteRow(val id:String)

data class CatalogCount(val source:String,val kind:String,val count:Int)
data class GuideCount(val source:String,val count:Int)
data class GroupCount(val category:String,val count:Int)
data class BrowseGroup(val country:String,val category:String,val count:Int)
data class ManagedGroup(val country:String,val category:String,val count:Int,val hiddenCount:Int)
@Entity(tableName="visibility_rules",primaryKeys=["source","kind","scope","target"])
data class VisibilityRule(val source:String,val kind:String,val scope:String,val target:String,val hidden:Boolean)
@Entity(tableName="country_overrides",primaryKeys=["source","kind","category"])
data class CountryOverride(val source:String,val kind:String,val category:String,val country:String)

@Entity(tableName="group_regions",primaryKeys=["source","kind","category"])
data class GroupRegion(val source:String,val kind:String,val category:String,val country:String)

private const val CLASSIFIED_SQL="SELECT v.*,COALESCE(o.country,r.country,'UNKNOWN') AS country FROM visible_catalog v LEFT JOIN group_regions r ON r.source=v.source AND r.kind=v.kind AND r.category=v.category LEFT JOIN country_overrides o ON o.source=v.source AND o.kind=v.kind AND o.category=v.category"
private const val MANAGED_SQL="SELECT c.*,COALESCE(i.hidden,g.hidden,n.hidden,t.hidden,0) AS hidden FROM classified_catalog c LEFT JOIN visibility_rules i ON i.source=c.source AND i.kind=c.kind AND i.scope='ITEM' AND i.target=c.id LEFT JOIN visibility_rules g ON g.source=c.source AND g.kind=c.kind AND g.scope='GROUP' AND g.target=c.category LEFT JOIN visibility_rules n ON n.source=c.source AND n.kind=c.kind AND n.scope='COUNTRY' AND n.target=c.country LEFT JOIN visibility_rules t ON t.source=c.source AND t.kind=c.kind AND t.scope='TYPE' AND t.target=''"
@Entity(tableName="manual_order",indices=[Index(value=["source","kind","scope","category","target"],unique=true)])
data class ManualRank(@PrimaryKey(autoGenerate=true) val seq:Long=0,val source:String,val kind:String,val scope:String,val category:String,val target:String,val position:Long?=null)
private const val ORDERED_SQL="SELECT m.*,COALESCE(n.position,n.seq) AS countryRank,COALESCE(g.position,g.seq) AS groupRank,COALESCE(i.position,i.seq) AS itemRank FROM managed_catalog m LEFT JOIN manual_order n ON n.source=m.source AND n.kind=m.kind AND n.scope='COUNTRY' AND n.category='' AND n.target=m.country LEFT JOIN manual_order g ON g.source=m.source AND g.kind=m.kind AND g.scope='GROUP' AND g.category='' AND g.target=m.category LEFT JOIN manual_order i ON i.source=m.source AND i.kind=m.kind AND i.scope='ITEM' AND i.category=m.category AND i.target=m.id"
private const val GROUP_ORDER="CASE WHEN countryRank IS NULL THEN 1 ELSE 0 END,countryRank,country,CASE WHEN groupRank IS NULL THEN 1 ELSE 0 END,groupRank,category COLLATE NOCASE,category"
private const val ITEM_ORDER="CASE WHEN itemRank IS NULL THEN 1 ELSE 0 END,itemRank,CASE WHEN providerOrder IS NULL THEN 1 ELSE 0 END,providerOrder,title COLLATE NOCASE,id"
/** As [MetadataFilterIdentity.token] and [MetadataFilterIdentity.searchAliasToken] write them. */
internal const val APPROVED_NAME="source||char(31)||id||char(31)||title||char(31)||COALESCE(releaseDate,'null')"
internal const val ALIAS_NAME="kind||char(31)||"+APPROVED_NAME+"||char(31)||COALESCE(releaseYear,'null')"
private const val SEARCH_TERMS_CTE="WITH RECURSIVE search_terms(term,rest) AS (SELECT '',:queryTerms UNION ALL SELECT substr(rest,1,instr(rest,',')-1),substr(rest,instr(rest,',')+1) FROM search_terms WHERE rest!='' AND instr(rest,',')>0)"
private const val SEARCH_ALIAS_CTE=SEARCH_TERMS_CTE+", "+ALIAS_KEYS_CTE+" "
private const val SEARCH_MATCH="(:search='' OR :normalizedSearch='' OR instr(normalizedTitle,:normalizedSearch)>0 OR instr(identityTitle,:normalizedSearch)>0 OR NOT EXISTS(SELECT 1 FROM search_terms WHERE term!='' AND instr(normalizedTitle,term)=0 AND instr(identityTitle,term)=0) OR ("+ALIAS_NAME+")"+IN_ALIAS_KEYS+")"
private const val METADATA_CTE=SEARCH_ALIAS_CTE+", "+APPROVED_KEYS_CTE+", watch_tokens(token,rest) AS (SELECT '',:watchTokens UNION ALL SELECT substr(rest,1,instr(rest,',')-1),substr(rest,instr(rest,',')+1) FROM watch_tokens WHERE rest!='' AND instr(rest,',')>0) "
private const val METADATA_WHERE=" AND (:metadataKeys IS NULL OR ("+APPROVED_NAME+")"+IN_APPROVED_KEYS+")"
private const val WATCH_WHERE=" AND (:watchMode=0 OR (:watchMode=1 AND (hex(source)||':'||hex(id)||':'||hex(generation)) IN (SELECT token FROM watch_tokens WHERE token!='')) OR (:watchMode=2 AND (hex(source)||':'||hex(id)||':'||hex(generation)) NOT IN (SELECT token FROM watch_tokens WHERE token!='')))"
private const val MEDIA_COLUMNS="source,generation,id,kind,title,category,epgId,seriesId,season,episode,hls,sealed,providerOrder,providerAdded,releaseDate,firstSeen,normalizedTitle,releaseYear,identityTitle,changeToken"

private const val KEY_OF_ROW="(SELECT k.streamKey FROM active_catalog l JOIN catalog k ON k.source=l.source AND k.generation IN (l.generation,l.copies) AND k.kind=l.kind WHERE l.source=:source AND l.kind=:kind AND k.id=:id AND k.streamKey!='')"
/** The streams of the accounts that go first. */
internal const val EARLIER_KEYS="SELECT e.streamKey FROM active_catalog x JOIN catalog e ON e.source=x.source AND e.kind=x.kind AND e.generation IN (x.generation,x.copies) WHERE x.kind=:kind AND x.source IN (:earlier) AND e.streamKey!=''"
private const val LABELLED="source=:source AND kind=:kind AND generation=:label"
private const val VISIBLE_CATALOG_SQL="SELECT c.*,s.firstSeen AS firstSeen FROM catalog c INNER JOIN active_catalog a ON c.source=a.source AND c.kind=a.kind AND c.generation=a.generation LEFT JOIN catalog_seen s ON c.source=s.source AND c.id=s.id"
private const val CATALOG_ORDER = "CASE WHEN :sort IN ('PROVIDER_ORDER','MANUAL') THEN source END ASC, " +
    "CASE WHEN :sort='MANUAL' AND countryRank IS NULL THEN 1 ELSE 0 END, CASE WHEN :sort='MANUAL' THEN countryRank END, CASE WHEN :sort='MANUAL' THEN country END, " +
    "CASE WHEN :sort='MANUAL' AND groupRank IS NULL THEN 1 ELSE 0 END, CASE WHEN :sort='MANUAL' THEN groupRank END, " +
    "CASE WHEN :sort='MANUAL' THEN category END COLLATE NOCASE, CASE WHEN :sort='MANUAL' THEN category END, " +
    "CASE WHEN :sort='MANUAL' AND itemRank IS NULL THEN 1 ELSE 0 END, CASE WHEN :sort='MANUAL' THEN itemRank END, " +
    "CASE WHEN :sort='MANUAL' AND providerOrder IS NULL THEN 1 ELSE 0 END, CASE WHEN :sort='MANUAL' THEN providerOrder END, " +
    "CASE WHEN :sort='PROVIDER_ORDER' AND providerOrder IS NULL THEN 1 " +
    "WHEN :sort IN ('ADDED_NEW','ADDED_OLD') AND providerAdded IS NULL THEN 1 " +
    "WHEN :sort IN ('RELEASE_NEW','RELEASE_OLD') AND releaseDate IS NULL THEN 1 " +
    "WHEN :sort IN ('SEEN_NEW','SEEN_OLD') AND firstSeen IS NULL THEN 1 ELSE 0 END ASC, " +
    "CASE WHEN :sort='PROVIDER_ORDER' THEN providerOrder END ASC, " +
    "CASE WHEN :sort='ADDED_NEW' THEN providerAdded END DESC, CASE WHEN :sort='ADDED_OLD' THEN providerAdded END ASC, " +
    "CASE WHEN :sort='RELEASE_NEW' THEN releaseDate END DESC, CASE WHEN :sort='RELEASE_OLD' THEN releaseDate END ASC, " +
    "CASE WHEN :sort='SEEN_NEW' THEN firstSeen END DESC, CASE WHEN :sort='SEEN_OLD' THEN firstSeen END ASC, " +
    // Without a date of the provider, or with the same one for everything, the year says what is new.
    "CASE WHEN :sort='ADDED_NEW' THEN releaseYear END DESC, " +
    "CASE WHEN :sort='TITLE_DESC' THEN title END COLLATE NOCASE DESC, " +
    "title COLLATE NOCASE ASC,source,id"

private const val PHYSICAL_ORDER = "CASE WHEN :sort='PROVIDER_ORDER' THEN source END ASC, " +
    "CASE WHEN :sort='PROVIDER_ORDER' AND providerOrder IS NULL THEN 1 " +
    "WHEN :sort IN ('ADDED_NEW','ADDED_OLD') AND providerAdded IS NULL THEN 1 " +
    "WHEN :sort IN ('RELEASE_NEW','RELEASE_OLD') AND releaseDate IS NULL THEN 1 " +
    "WHEN :sort IN ('SEEN_NEW','SEEN_OLD') AND firstSeen IS NULL THEN 1 ELSE 0 END ASC, " +
    "CASE WHEN :sort='PROVIDER_ORDER' THEN providerOrder END ASC, " +
    "CASE WHEN :sort='ADDED_NEW' THEN providerAdded END DESC, CASE WHEN :sort='ADDED_OLD' THEN providerAdded END ASC, " +
    "CASE WHEN :sort='RELEASE_NEW' THEN releaseDate END DESC, CASE WHEN :sort='RELEASE_OLD' THEN releaseDate END ASC, " +
    "CASE WHEN :sort='SEEN_NEW' THEN firstSeen END DESC, CASE WHEN :sort='SEEN_OLD' THEN firstSeen END ASC, " +
    // Without a date of the provider, or with the same one for everything, the year says what is new.
    "CASE WHEN :sort='ADDED_NEW' THEN releaseYear END DESC, " +
    "CASE WHEN :sort='TITLE_DESC' THEN title END COLLATE NOCASE DESC, title COLLATE NOCASE ASC,source,id"

/** The channels that have a guide in this period, chosen and sorted by the same rules as the channel list. */
private const val GUIDE_HEAD=SEARCH_TERMS_CTE+" SELECT " + MEDIA_COLUMNS + " FROM "
private const val GUIDE_CHANNELS=" WHERE c.hidden=0 AND c.source IN (:sources) AND c.kind='TV' AND c.epgId!='' AND ((:groupName='' AND :groupRegion='') OR c.category=:groupName) AND (:groupRegion='' OR c.country=:groupRegion) AND c.country NOT IN (:excludedRegions) AND (:navCountry IS NULL OR c.country=:navCountry) AND (:navCategory IS NULL OR c.category=:navCategory) AND (:addedAfter IS NULL OR (c.providerAdded>=:addedAfter AND c.providerAdded<=:addedBefore)) AND (:onlyFavorites=0 OR (hex(c.source)||':'||hex(c.kind)||':'||hex(c.id)) IN (SELECT hex(source)||':'||hex(kind)||':'||hex(id) FROM personal_library_entries WHERE profile=:profile AND collection='FAVORITE'))"
private const val GUIDE_NAME="(instr(c.normalizedTitle,:normalizedSearch)>0 OR NOT EXISTS(SELECT 1 FROM search_terms WHERE term!='' AND instr(c.normalizedTitle,term)=0))"
private const val GUIDE_WHERE=GUIDE_CHANNELS+" AND EXISTS(SELECT 1 FROM visible_programmes p WHERE p.source=c.source AND p.channel=c.epgId AND p.end>:start AND p.start<:end AND (:search='' OR :normalizedSearch='' OR instr(c.normalizedTitle,:normalizedSearch)>0 OR instr(p.normalizedTitle,:normalizedSearch)>0 OR NOT EXISTS(SELECT 1 FROM search_terms WHERE term!='' AND instr(c.normalizedTitle,term)=0) OR NOT EXISTS(SELECT 1 FROM search_terms WHERE term!='' AND instr(p.normalizedTitle,term)=0))) ORDER BY "

internal const val MANUAL_WINDOW_SQL=METADATA_CTE + ", page_keys AS (SELECT source AS ks,generation AS kg,id AS ki FROM ordered_catalog WHERE hidden=0 AND source IN (:sources) AND kind=:kind AND ((:groupName='' AND :groupRegion='') OR category=:groupName) AND (:groupRegion='' OR country=:groupRegion) AND country NOT IN (:excludedRegions) AND (:navCountry IS NULL OR country=:navCountry) AND (:navCategory IS NULL OR category=:navCategory) AND " + SEARCH_MATCH + " AND (:yearFrom IS NULL OR releaseYear>=:yearFrom) AND (:yearTo IS NULL OR releaseYear<=:yearTo) AND (:addedAfter IS NULL OR (providerAdded>=:addedAfter AND providerAdded<=:addedBefore)) AND (:onlyFavorites=0 OR (hex(source)||':'||hex(kind)||':'||hex(id)) IN (SELECT hex(source)||':'||hex(kind)||':'||hex(id) FROM personal_library_entries WHERE profile=:profile AND collection='FAVORITE'))" + METADATA_WHERE + WATCH_WHERE + " ORDER BY " + CATALOG_ORDER + " LIMIT :limit OFFSET :offset) SELECT " + MEDIA_COLUMNS + " FROM page_keys CROSS JOIN ordered_catalog WHERE source=ks AND generation=kg AND id=ki ORDER BY " + CATALOG_ORDER
internal const val PHYSICAL_WINDOW_SQL=METADATA_CTE + ", page_keys AS (SELECT source AS ks,generation AS kg,id AS ki FROM managed_catalog WHERE hidden=0 AND source IN (:sources) AND kind=:kind AND ((:groupName='' AND :groupRegion='') OR category=:groupName) AND (:groupRegion='' OR country=:groupRegion) AND country NOT IN (:excludedRegions) AND (:navCountry IS NULL OR country=:navCountry) AND (:navCategory IS NULL OR category=:navCategory) AND " + SEARCH_MATCH + " AND (:yearFrom IS NULL OR releaseYear>=:yearFrom) AND (:yearTo IS NULL OR releaseYear<=:yearTo) AND (:addedAfter IS NULL OR (providerAdded>=:addedAfter AND providerAdded<=:addedBefore)) AND (:onlyFavorites=0 OR (hex(source)||':'||hex(kind)||':'||hex(id)) IN (SELECT hex(source)||':'||hex(kind)||':'||hex(id) FROM personal_library_entries WHERE profile=:profile AND collection='FAVORITE'))" + METADATA_WHERE + WATCH_WHERE + " ORDER BY " + PHYSICAL_ORDER + " LIMIT :limit OFFSET :offset) SELECT " + MEDIA_COLUMNS + " FROM page_keys CROSS JOIN visible_catalog WHERE source=ks AND generation=kg AND id=ki ORDER BY " + PHYSICAL_ORDER

data class KnowledgeCatalogRow(val source:String,val id:String,val kind:String,val title:String,val releaseYear:Int?,val releaseDate:Long?)
@DatabaseView(viewName="visible_catalog",value=VISIBLE_CATALOG_SQL)
data class VisibleCatalog(val source:String,val generation:String,val id:String,val kind:String,val title:String,val category:String,val epgId:String,val seriesId:String,val season:Int,val episode:Int,val hls:Boolean,val sealed:ByteArray,val providerOrder:Long?=null,val providerAdded:Long?=null,val releaseDate:Long?=null,val firstSeen:Long?=null,val normalizedTitle:String=SearchNormalizer.normalize(title),val releaseYear:Int?=catalogReleaseYear(kind,title,releaseDate),@ColumnInfo(defaultValue="''") val identityTitle:String=mediaIdentity(kind,title,releaseDate).key,val changeToken:String?=null)

@DatabaseView(viewName="classified_catalog",value=CLASSIFIED_SQL)
data class ClassifiedCatalog(@Embedded val row:VisibleCatalog,val country:String)
@DatabaseView(viewName="managed_catalog",value=MANAGED_SQL)
data class ManagedCatalog(@Embedded val row:VisibleCatalog,val country:String,val hidden:Boolean)

@DatabaseView(viewName="ordered_catalog",value=ORDERED_SQL)
data class OrderedCatalog(@Embedded val row:ManagedCatalog,val countryRank:Long?,val groupRank:Long?,val itemRank:Long?)

data class FoundProgramme(@Embedded val programme:VisibleProgramme,val channelId:String,val channelTitle:String)
data class GuideSpan(val start:Long,val end:Long)
@DatabaseView(viewName="visible_programmes",value="SELECT p.* FROM programmes p INNER JOIN active_guide a ON p.source=a.source AND p.generation=a.generation")
data class VisibleProgramme(val source:String,val generation:String,val id:String,val channel:String,val title:String,val start:Long,val end:Long,val sealed:ByteArray,val normalizedTitle:String=SearchNormalizer.normalize(title))


/** Filter physical rows first. Use a deterministic representative without window functions (API 29). */
private const val BROWSE_FILTERS="hidden=0 AND source IN (:sources) AND kind=:kind AND ((:groupName='' AND :groupRegion='') OR category=:groupName) AND (:groupRegion='' OR country=:groupRegion) AND country NOT IN (:excludedRegions) AND (:yearFrom IS NULL OR releaseYear>=:yearFrom) AND (:yearTo IS NULL OR releaseYear<=:yearTo) AND (:addedAfter IS NULL OR (providerAdded>=:addedAfter AND providerAdded<=:addedBefore)) AND (:onlyFavorites=0 OR (hex(source)||':'||hex(kind)||':'||hex(id)) IN (SELECT hex(source)||':'||hex(kind)||':'||hex(id) FROM personal_library_entries WHERE profile=:profile AND collection='FAVORITE'))"
private const val BROWSE_PREDICATES=BROWSE_FILTERS+" AND "+SEARCH_MATCH
private const val GROUP_ELIGIBLE_PREFIX=METADATA_CTE + ", eligible AS (SELECT source,id,kind,identityTitle,CASE WHEN "+SEARCH_MATCH+" THEN 1 ELSE 0 END AS matched FROM managed_catalog WHERE " + BROWSE_FILTERS + METADATA_WHERE + WATCH_WHERE + " AND ("+SEARCH_MATCH+" OR EXISTS (SELECT 1 FROM logical_member m WHERE m.source=managed_catalog.source AND m.id=managed_catalog.id AND m.kind=managed_catalog.kind AND m.logicalId LIKE 'canonical:%'))"
private const val GROUP_RELATIONS="), " +
    "valid_publication AS (SELECT p.kind,p.identityTitle,p.evidence FROM logical_publication p WHERE p.session=:session AND p.sourceScope=:sourceScope AND p.publishedAt<=:cutoff AND p.catalogStamp=(" + ACTIVE_IDENTITY_STAMP + ")), " +
    "keyed_all AS (SELECT e.source,e.id,e.kind,e.matched,hex(e.source)||':'||hex(e.id) AS physicalKey,CASE WHEN p.evidence IS NOT NULL THEN 'g:'||m.logicalId ELSE 's:'||hex(e.source)||':'||hex(e.id) END AS presentationKey FROM eligible e LEFT JOIN logical_member m ON m.source=e.source AND m.id=e.id AND m.kind=e.kind AND m.identityTitle=e.identityTitle LEFT JOIN valid_publication p ON p.kind=m.kind AND p.identityTitle=m.identityTitle AND p.evidence=m.evidence), " +
    "keyed AS (SELECT * FROM keyed_all WHERE matched=1 OR (presentationKey LIKE 'g:canonical:%' AND presentationKey IN (SELECT presentationKey FROM keyed_all WHERE matched=1))), grouped AS (SELECT presentationKey,MIN(CASE WHEN matched=1 THEN physicalKey END) AS representative,COUNT(*) AS variantCount FROM keyed GROUP BY presentationKey) "
private const val GROUP_ELIGIBLE=GROUP_ELIGIBLE_PREFIX + GROUP_RELATIONS
private const val WINDOW_TITLES=" AND (identityTitle IN (:titles) OR identityTitle IN (SELECT m.identityTitle FROM logical_member m WHERE m.kind=:kind AND m.logicalId IN (SELECT logicalId FROM logical_member WHERE kind=:kind AND identityTitle IN (:titles))))"
private const val SEAMLESS_MEMBERS=GROUP_ELIGIBLE_PREFIX + WINDOW_TITLES + GROUP_RELATIONS + "SELECT k.source,k.id,k.presentationKey,g.variantCount FROM keyed k JOIN grouped g ON g.presentationKey=k.presentationKey WHERE k.id IN (:loadedIds) AND k.presentationKey LIKE 'g:%' AND g.variantCount>1"
private const val SEAMLESS_LANGUAGE_ROWS=GROUP_ELIGIBLE_PREFIX + WINDOW_TITLES + GROUP_RELATIONS + "SELECT k.presentationKey,g.variantCount,o.title,o.category FROM keyed k JOIN grouped g ON g.presentationKey=k.presentationKey JOIN ordered_catalog o ON o.source=k.source AND o.id=k.id AND o.kind=k.kind WHERE k.presentationKey LIKE 'g:%' AND g.variantCount>1 AND k.presentationKey IN (SELECT presentationKey FROM keyed WHERE id IN (:loadedIds)) ORDER BY k.presentationKey,k.source,k.id LIMIT 2001"
private const val GROUP_PAGE=GROUP_ELIGIBLE + "SELECT " + MEDIA_COLUMNS + ",presentationKey,variantCount FROM (SELECT o.*,g.presentationKey,g.variantCount FROM grouped g JOIN keyed k ON k.presentationKey=g.presentationKey AND k.physicalKey=g.representative JOIN ordered_catalog o ON o.source=k.source AND o.id=k.id AND o.kind=k.kind) ORDER BY " + CATALOG_ORDER
// Lightweight discovery projection: no encrypted payloads or remote lookups until a card is composed.
private const val RAIL_ROWS=GROUP_ELIGIBLE + "SELECT source,generation,id,title,category,releaseDate,presentationKey,variantCount,providerAdded AS added,releaseYear AS year FROM (SELECT o.*,CASE WHEN :bundled=1 THEN k.presentationKey ELSE 's:'||hex(k.source)||':'||hex(k.id) END AS presentationKey,CASE WHEN :bundled=1 THEN g.variantCount ELSE 1 END AS variantCount FROM keyed k JOIN grouped g ON g.presentationKey=k.presentationKey JOIN ordered_catalog o ON o.source=k.source AND o.id=k.id AND o.kind=k.kind WHERE k.matched=1) ORDER BY " + CATALOG_ORDER
// Foreground discovery uses a single ordered locator scan and indexed membership joins.
// Counts are reduced in memory; no repeated managed_catalog joins or optional read gate.
internal const val RAIL_PROJECTION_SQL=METADATA_CTE +
    ", eligible AS (SELECT source,generation,id,title,category,releaseDate,kind,identityTitle,providerOrder,providerAdded,firstSeen,releaseYear,country,countryRank,groupRank,itemRank,CASE WHEN "+SEARCH_MATCH+" THEN 1 ELSE 0 END AS matched FROM ordered_catalog WHERE "+BROWSE_FILTERS+METADATA_WHERE+WATCH_WHERE+
    " AND ("+SEARCH_MATCH+" OR (:bundled=1 AND EXISTS (SELECT 1 FROM logical_member m WHERE m.source=ordered_catalog.source AND m.id=ordered_catalog.id AND m.kind=ordered_catalog.kind AND m.logicalId LIKE 'canonical:%')))) "+
    "SELECT source,generation,id,title,category,releaseDate,presentationKey,matched,providerAdded AS added,releaseYear AS year FROM (SELECT e.*,CASE WHEN :bundled=1 AND p.evidence IS NOT NULL THEN 'g:'||m.logicalId ELSE 's:'||hex(e.source)||':'||hex(e.id) END AS presentationKey FROM eligible e LEFT JOIN logical_member m ON :bundled=1 AND m.source=e.source AND m.id=e.id AND m.kind=e.kind AND m.identityTitle=e.identityTitle LEFT JOIN logical_publication p ON p.kind=m.kind AND p.identityTitle=m.identityTitle AND p.evidence=m.evidence AND p.session=:session AND p.sourceScope=:sourceScope AND p.catalogStamp=("+ACTIVE_IDENTITY_STAMP+")) ORDER BY "+CATALOG_ORDER
internal const val RAIL_CARD_SQL="SELECT "+MEDIA_COLUMNS+" FROM managed_catalog WHERE hidden=0 AND source=:source AND kind=:kind AND generation=:generation AND id=:id LIMIT 1"
/** Group saved rows before paging: only current, confirmed canonical membership earns a shared card.
 * Keep selection profile/collection-local; hidden, disabled and unsaved physical rows do not contribute. */
internal const val LIBRARY_GROUP_PAGE=SEARCH_ALIAS_CTE +
    ", saved AS (SELECT "+MEDIA_COLUMNS+",CASE WHEN "+SEARCH_MATCH+" THEN 1 ELSE 0 END AS matched FROM managed_catalog WHERE hidden=0 AND source IN (:sources) AND (:kind='' OR kind=:kind OR (:kind='SERIES' AND kind='EPISODE')) AND (hex(source)||':'||hex(kind)||':'||hex(id)) IN (SELECT hex(source)||':'||hex(kind)||':'||hex(id) FROM personal_library_entries WHERE profile=:profile AND collection=:collection)), "+
    "keyed AS (SELECT s.*,hex(s.source)||':'||hex(s.id) AS physicalKey,CASE WHEN p.evidence IS NOT NULL THEN 'g:'||m.logicalId ELSE 's:'||hex(s.source)||':'||hex(s.id) END AS presentationKey FROM saved s LEFT JOIN logical_member m ON s.kind IN ('MOVIE','SERIES') AND m.source=s.source AND m.id=s.id AND m.kind=s.kind AND m.identityTitle=s.identityTitle AND m.logicalId LIKE 'canonical:%' AND m.confidence IN ('CONFIRMED','USER_CONFIRMED','POSTER_CONFIRMED') LEFT JOIN logical_publication p ON p.kind=m.kind AND p.identityTitle=m.identityTitle AND p.evidence=m.evidence AND p.session=:session AND p.sourceScope=:sourceScope AND p.catalogStamp=("+ACTIVE_IDENTITY_STAMP+")), "+
    "grouped AS (SELECT kind,presentationKey,MIN(CASE WHEN matched=1 THEN physicalKey END) AS representative,COUNT(*) AS variantCount FROM keyed GROUP BY kind,presentationKey HAVING MAX(matched)=1) "+
    "SELECT "+MEDIA_COLUMNS+",presentationKey,variantCount FROM (SELECT k.*,g.variantCount FROM grouped g JOIN keyed k ON k.kind=g.kind AND k.presentationKey=g.presentationKey AND k.physicalKey=g.representative) ORDER BY title COLLATE NOCASE,source,kind,id"

/** Current confirmed saved-library peers: lead with the saved/selected groups instead of projecting the entire catalog. */
private const val LIBRARY_PEER_JOINS=" JOIN managed_catalog v ON v.source=m.source AND v.kind=m.kind AND v.id=m.id AND v.identityTitle=m.identityTitle JOIN logical_publication p ON p.kind=m.kind AND p.identityTitle=m.identityTitle AND p.evidence=m.evidence AND p.session=:session AND p.sourceScope=:sourceScope AND p.catalogStamp=("+ACTIVE_IDENTITY_STAMP+") "
private const val LIBRARY_PEER_ELIGIBLE="v.hidden=0 AND m.source IN (:sources) AND m.kind IN ('MOVIE','SERIES') AND m.logicalId LIKE 'canonical:%' AND m.confidence IN ('CONFIRMED','USER_CONFIRMED','POSTER_CONFIRMED')"
internal const val LIBRARY_MARKED_PEERS="WITH saved_groups AS (SELECT DISTINCT m.kind,m.logicalId FROM personal_library_entries s JOIN logical_member m ON m.source=s.source AND m.kind=s.kind AND m.id=s.id"+LIBRARY_PEER_JOINS+"WHERE s.profile=:profile AND s.collection=:collection AND "+LIBRARY_PEER_ELIGIBLE+") SELECT DISTINCT m.source,m.kind,m.id FROM saved_groups g JOIN logical_member m ON m.kind=g.kind AND m.logicalId=g.logicalId"+LIBRARY_PEER_JOINS+"WHERE "+LIBRARY_PEER_ELIGIBLE
internal const val LIBRARY_SELECTED_SAVED_PEERS="WITH chosen_group AS (SELECT m.kind,m.logicalId FROM logical_member m"+LIBRARY_PEER_JOINS+"WHERE m.source=:chosenSource AND m.kind=:chosenKind AND m.id=:chosenId AND "+LIBRARY_PEER_ELIGIBLE+") SELECT DISTINCT m.source,m.kind,m.id FROM chosen_group g JOIN logical_member m ON m.kind=g.kind AND m.logicalId=g.logicalId JOIN personal_library_entries s ON s.source=m.source AND s.kind=m.kind AND s.id=m.id"+LIBRARY_PEER_JOINS+"WHERE s.profile=:profile AND s.collection=:collection AND "+LIBRARY_PEER_ELIGIBLE

/** Movie peers seeded only by exact current catalog rows with validated local watch entries. */
internal const val WATCH_MOVIE_PEERS="WITH watched_groups AS (SELECT DISTINCT m.logicalId FROM logical_member m"+LIBRARY_PEER_JOINS+"WHERE m.kind='MOVIE' AND "+LIBRARY_PEER_ELIGIBLE+" AND (hex(v.source)||':'||hex(v.id)||':'||hex(v.generation)) IN (:seedTokens)) SELECT DISTINCT v.source,v.id,v.generation,m.logicalId,v.identityTitle FROM watched_groups g JOIN logical_member m ON m.logicalId=g.logicalId"+LIBRARY_PEER_JOINS+"WHERE m.kind='MOVIE' AND "+LIBRARY_PEER_ELIGIBLE

data class WatchMoviePeer(val source:String,val id:String,val generation:String,val logicalId:String,val identityTitle:String)

data class RailProjectionRow(val source:String,val generation:String,val id:String,val title:String,val category:String,val releaseDate:Long?,val presentationKey:String,val matched:Boolean,val added:Long?=null,val year:Int?=null)
data class CatalogRailRow(val source:String,val generation:String,val id:String,val title:String,val category:String,val releaseDate:Long?,val presentationKey:String,val variantCount:Int,val added:Long?=null,val year:Int?=null)
data class GroupedCatalogRow(@Embedded val row:VisibleCatalog,val presentationKey:String,val variantCount:Int)
data class PhysicalCatalogKey(val source:String,val id:String)
data class SeamlessMember(val source:String,val id:String,val presentationKey:String,val variantCount:Int)
data class SeamlessLanguageRow(val presentationKey:String,val variantCount:Int,val title:String,val category:String)

@Dao
interface CatalogDao {
    @Query(RAIL_PROJECTION_SQL) suspend fun railProjection(sources:List<String>,kind:String,groupName:String,search:String,onlyFavorites:Boolean,excludedRegions:List<String> = emptyList(),groupRegion:String="",yearFrom:Int?=null,yearTo:Int?=null,addedAfter:Long?=null,addedBefore:Long=Long.MAX_VALUE,normalizedSearch:String=SearchNormalizer.normalize(search),metadataKeys:KeyList?=null,session:String,sourceScope:String,bundled:Boolean,sort:String,watchMode:Int=0,watchTokens:String="",profile:String=DEFAULT_WATCH_PROFILE,queryTerms:String=SearchNormalizer.encodedTerms(search),searchAliasKeys:KeyList=KeyList.NONE):List<RailProjectionRow>
    /** One stream of the catalog that is active now, unless it is hidden. */
    @Query("SELECT "+MEDIA_COLUMNS+" FROM managed_catalog WHERE hidden=0 AND source=:source AND kind=:kind AND id=:id LIMIT 1") suspend fun shownRow(source:String,kind:String,id:String):VisibleCatalog?
    @Query(RAIL_CARD_SQL) suspend fun railCard(source:String,kind:String,generation:String,id:String):VisibleCatalog?
    @Query(RAIL_ROWS) fun railRows(sources:List<String>,kind:String,groupName:String,search:String,onlyFavorites:Boolean,excludedRegions:List<String> = emptyList(),groupRegion:String="",yearFrom:Int?=null,yearTo:Int?=null,addedAfter:Long?=null,addedBefore:Long=Long.MAX_VALUE,normalizedSearch:String=SearchNormalizer.normalize(search),metadataKeys:KeyList?=null,session:String,sourceScope:String,cutoff:Long=Long.MAX_VALUE,bundled:Boolean,sort:String,watchMode:Int=0,watchTokens:String="",profile:String=DEFAULT_WATCH_PROFILE,queryTerms:String=SearchNormalizer.encodedTerms(search),searchAliasKeys:KeyList=KeyList.NONE):Flow<List<CatalogRailRow>>
    @Query("SELECT title FROM managed_catalog WHERE hidden=0 AND source IN (:sources) AND kind IN ('MOVIE','SERIES') AND (title LIKE '%[%' OR title LIKE '%(%') ORDER BY source,kind,id LIMIT 512")
    suspend fun titleRuleSamples(sources:List<String>):List<String>
    @Query(GROUP_PAGE) fun groupedPage(sources:List<String>,kind:String,groupName:String,search:String,onlyFavorites:Boolean,sort:String="TITLE_ASC",excludedRegions:List<String> = emptyList(),groupRegion:String="",yearFrom:Int?=null,yearTo:Int?=null,addedAfter:Long?=null,addedBefore:Long=Long.MAX_VALUE,normalizedSearch:String=SearchNormalizer.normalize(search),metadataKeys:KeyList?=null,session:String,sourceScope:String,cutoff:Long=Long.MAX_VALUE,watchMode:Int=0,watchTokens:String="",profile:String=DEFAULT_WATCH_PROFILE,queryTerms:String=SearchNormalizer.encodedTerms(search),searchAliasKeys:KeyList=KeyList.NONE):PagingSource<Int,GroupedCatalogRow>
    @Query(GROUP_ELIGIBLE+"SELECT COUNT(*) FROM grouped") fun groupedCount(sources:List<String>,kind:String,groupName:String,search:String,onlyFavorites:Boolean,excludedRegions:List<String> = emptyList(),groupRegion:String="",yearFrom:Int?=null,yearTo:Int?=null,addedAfter:Long?=null,addedBefore:Long=Long.MAX_VALUE,normalizedSearch:String=SearchNormalizer.normalize(search),metadataKeys:KeyList?=null,session:String,sourceScope:String,cutoff:Long=Long.MAX_VALUE,watchMode:Int=0,watchTokens:String="",profile:String=DEFAULT_WATCH_PROFILE,queryTerms:String=SearchNormalizer.encodedTerms(search),searchAliasKeys:KeyList=KeyList.NONE):Flow<Int>
    @Query(SEAMLESS_MEMBERS) fun seamlessMembers(sources:List<String>,kind:String,groupName:String,search:String,onlyFavorites:Boolean,excludedRegions:List<String> = emptyList(),groupRegion:String="",yearFrom:Int?=null,yearTo:Int?=null,addedAfter:Long?=null,addedBefore:Long=Long.MAX_VALUE,normalizedSearch:String=SearchNormalizer.normalize(search),metadataKeys:KeyList?=null,session:String,sourceScope:String,cutoff:Long=Long.MAX_VALUE,titles:List<String>,loadedIds:List<String>,watchMode:Int=0,watchTokens:String="",profile:String=DEFAULT_WATCH_PROFILE,queryTerms:String=SearchNormalizer.encodedTerms(search),searchAliasKeys:KeyList=KeyList.NONE):Flow<List<SeamlessMember>>
    @Query(SEAMLESS_LANGUAGE_ROWS) fun seamlessLanguageRows(sources:List<String>,kind:String,groupName:String,search:String,onlyFavorites:Boolean,excludedRegions:List<String> = emptyList(),groupRegion:String="",yearFrom:Int?=null,yearTo:Int?=null,addedAfter:Long?=null,addedBefore:Long=Long.MAX_VALUE,normalizedSearch:String=SearchNormalizer.normalize(search),metadataKeys:KeyList?=null,session:String,sourceScope:String,cutoff:Long=Long.MAX_VALUE,titles:List<String>,loadedIds:List<String>,watchMode:Int=0,watchTokens:String="",profile:String=DEFAULT_WATCH_PROFILE,queryTerms:String=SearchNormalizer.encodedTerms(search),searchAliasKeys:KeyList=KeyList.NONE):Flow<List<SeamlessLanguageRow>>
    @Query(METADATA_CTE+"SELECT source,id FROM ordered_catalog WHERE "+BROWSE_PREDICATES+METADATA_WHERE+WATCH_WHERE+" AND identityTitle=:title")
    suspend fun detailEligible(sources:List<String>,kind:String,groupName:String,search:String,onlyFavorites:Boolean,excludedRegions:List<String> = emptyList(),groupRegion:String="",yearFrom:Int?=null,yearTo:Int?=null,addedAfter:Long?=null,addedBefore:Long=Long.MAX_VALUE,normalizedSearch:String=SearchNormalizer.normalize(search),metadataKeys:KeyList?=null,title:String,watchMode:Int=0,watchTokens:String="",profile:String=DEFAULT_WATCH_PROFILE,queryTerms:String=SearchNormalizer.encodedTerms(search),searchAliasKeys:KeyList=KeyList.NONE):List<PhysicalCatalogKey>
    @Query("SELECT "+MEDIA_COLUMNS+" FROM managed_catalog WHERE hidden=0 AND kind IN ('MOVIE','EPISODE') AND id IN (:ids) AND id IN (SELECT id FROM visible_catalog GROUP BY id HAVING COUNT(*)=1)")
    suspend fun legacyWatchRows(ids:List<String>):List<VisibleCatalog>
    @Query("SELECT identityTitle FROM visible_catalog WHERE source=:source AND id=:id AND kind=:kind AND title=:title AND releaseDate IS :releaseDate LIMIT 1")
    suspend fun identityBucketForLocator(source:String,id:String,kind:String,title:String,releaseDate:Long?):String?
    @Query(SEARCH_ALIAS_CTE+"SELECT "+MEDIA_COLUMNS+" FROM managed_catalog WHERE hidden=0 AND source IN (:sources) AND (:kind='' OR kind=:kind OR (:kind='SERIES' AND kind='EPISODE')) AND " + SEARCH_MATCH + " AND ((:recover=0 AND (hex(source)||':'||hex(kind)||':'||hex(id)) IN (SELECT hex(source)||':'||hex(kind)||':'||hex(id) FROM personal_library_entries WHERE profile=:profile AND collection=:collection)) OR (:recover=1 AND :profile='local-default' AND id IN (SELECT id FROM favorites) AND (hex(source)||':'||hex(kind)||':'||hex(id)) NOT IN (SELECT hex(source)||':'||hex(kind)||':'||hex(id) FROM personal_library_entries WHERE profile=:profile AND collection='FAVORITE'))) ORDER BY title COLLATE NOCASE,source,kind,id")
    fun libraryPage(profile:String,collection:String,sources:List<String>,kind:String,search:String,recover:Boolean,normalizedSearch:String=SearchNormalizer.normalize(search),queryTerms:String=SearchNormalizer.encodedTerms(search),searchAliasKeys:KeyList=KeyList.NONE):PagingSource<Int,VisibleCatalog>
    @Query(WATCH_MOVIE_PEERS)
    suspend fun watchMoviePeers(sources:List<String>,session:String,sourceScope:String,seedTokens:List<String>):List<WatchMoviePeer>
    @Query(LIBRARY_MARKED_PEERS)
    fun markedLibraryPeers(profile:String,collection:String,sources:List<String>,session:String,sourceScope:String):Flow<List<LibraryMediaRef>>
    @Query(LIBRARY_SELECTED_SAVED_PEERS)
    suspend fun selectedSavedLibraryPeers(profile:String,collection:String,sources:List<String>,session:String,sourceScope:String,chosenSource:String,chosenKind:String,chosenId:String):List<LibraryMediaRef>
    @Query(LIBRARY_GROUP_PAGE)
    fun groupedLibraryPage(profile:String,collection:String,sources:List<String>,kind:String,search:String,session:String,sourceScope:String,normalizedSearch:String=SearchNormalizer.normalize(search),queryTerms:String=SearchNormalizer.encodedTerms(search),searchAliasKeys:KeyList=KeyList.NONE):PagingSource<Int,GroupedCatalogRow>
    @Query("SELECT "+MEDIA_COLUMNS+" FROM managed_catalog WHERE hidden=0 AND source IN (:sources) AND kind=:kind AND normalizedTitle=:normalizedTitle AND releaseYear=:year ORDER BY source,id LIMIT 2")
    suspend fun knowledgePilotRows(sources:List<String>,kind:String,normalizedTitle:String,year:Int):List<VisibleCatalog>
    /** Keyset page over light identity columns; callers verify visibility for exact hits only. */
    @Query("SELECT source,id,kind,title,releaseYear,releaseDate FROM visible_catalog WHERE source=:source AND kind=:kind AND id>:after ORDER BY id LIMIT :limit")
    suspend fun knowledgeRows(source:String,kind:String,after:String,limit:Int):List<KnowledgeCatalogRow>
    /** Which streams carry a title now, whatever is shown. */
    @Query("SELECT c.source||'/'||c.id FROM catalog c JOIN active_catalog a ON a.source=c.source AND a.kind=c.kind AND a.generation=c.generation WHERE c.kind=:kind AND c.identityTitle=:title ORDER BY 1 LIMIT 257")
    suspend fun titleStreams(kind:String,title:String):List<String>
    @Query("SELECT "+MEDIA_COLUMNS+" FROM managed_catalog WHERE hidden=0 AND source=:source AND kind=:kind AND id=:id LIMIT 1")
    suspend fun ownPlayableRow(source:String,kind:String,id:String):VisibleCatalog?
    /** A row that may be played: one that is shown, or its copy at another account of the provider while the shown one is not hidden. */
    suspend fun playableRow(source:String,kind:String,id:String):VisibleCatalog?=
        ownPlayableRow(source,kind,id) ?: copyRow(source,kind,id)?.takeIf{shownTwins(source,kind,id).isNotEmpty()}
    @Query("SELECT "+MEDIA_COLUMNS+" FROM (SELECT c.*,NULL AS firstSeen FROM active_catalog a JOIN catalog c ON c.source=a.source AND c.generation=a.copies AND c.kind=a.kind WHERE a.source=:source AND a.kind=:kind AND c.id=:id)")
    suspend fun copyRow(source:String,kind:String,id:String):VisibleCatalog?
    /** The same stream where the catalog shows it, seen from the row of another account. */
    @Query("SELECT "+MEDIA_COLUMNS+" FROM managed_catalog WHERE hidden=0 AND kind=:kind AND +source!=:source AND streamKey="+KEY_OF_ROW+" ORDER BY +source")
    suspend fun shownTwins(source:String,kind:String,id:String):List<VisibleCatalog>
    /** The same stream as the account [other] has it, shown or not. */
    @Query("SELECT "+MEDIA_COLUMNS+" FROM (SELECT t.*,NULL AS firstSeen FROM catalog t JOIN active_catalog o ON o.source=t.source AND o.kind=t.kind AND t.generation IN (o.generation,o.copies) WHERE t.streamKey="+KEY_OF_ROW+" AND t.kind=:kind AND +t.source=:other) LIMIT 1")
    suspend fun twinAt(source:String,kind:String,id:String,other:String):VisibleCatalog?
    @Query("SELECT * FROM active_catalog") suspend fun activeCatalogs():List<ActiveCatalog>
    @Query("SELECT * FROM active_catalog WHERE source=:source AND kind=:kind") suspend fun activeCatalog(source:String,kind:String):ActiveCatalog?
    @Query("SELECT DISTINCT e.streamKey FROM catalog e JOIN active_catalog x ON x.source=e.source AND x.kind=e.kind AND e.generation IN (x.generation,x.copies) WHERE e.streamKey IN (:keys) AND e.kind=:kind AND +e.source IN (:earlier)")
    suspend fun knownKeys(kind:String,earlier:List<String>,keys:List<String>):List<String>
    @Query("SELECT COUNT(*) FROM catalog WHERE "+LABELLED+" AND streamKey IN ("+EARLIER_KEYS+")") suspend fun known(source:String,kind:String,label:String,earlier:List<String>):Int
    @Query("UPDATE catalog SET generation=:next WHERE "+LABELLED+" AND streamKey IN ("+EARLIER_KEYS+")") suspend fun moveKnown(source:String,kind:String,label:String,next:String,earlier:List<String>)
    @Query("UPDATE catalog SET generation=:next WHERE "+LABELLED+" AND (streamKey IS NULL OR streamKey NOT IN ("+EARLIER_KEYS+"))") suspend fun moveUnknown(source:String,kind:String,label:String,next:String,earlier:List<String>)
    @Query("UPDATE catalog SET generation=:next WHERE "+LABELLED) suspend fun relabel(source:String,kind:String,label:String,next:String)
    @Query("INSERT OR IGNORE INTO personal_library_entries(profile,collection,source,kind,id) SELECT p.profile,p.collection,v.source,v.kind,v.id FROM personal_library_entries p JOIN active_catalog a ON a.source=p.source AND a.kind=p.kind JOIN catalog c ON c.source=p.source AND c.generation IN (a.generation,a.copies) AND c.id=p.id AND c.kind=p.kind JOIN catalog v ON v.streamKey=c.streamKey AND v.kind=c.kind JOIN active_catalog w ON w.source=v.source AND w.kind=v.kind AND w.generation=v.generation WHERE c.streamKey!='' AND +v.source IN (:enabled) AND v.source!=p.source")
    suspend fun libraryToShown(enabled:List<String>)
    @Query("DELETE FROM personal_library_entries WHERE source IN (:enabled) AND EXISTS (SELECT 1 FROM active_catalog a JOIN catalog c ON c.source=a.source AND c.generation=a.copies AND c.kind=a.kind WHERE a.source=personal_library_entries.source AND a.kind=personal_library_entries.kind AND c.id=personal_library_entries.id)")
    suspend fun dropCopiedLibrary(enabled:List<String>)
    /** How much each account offers of what another account at the provider already shows. */
    @Query("SELECT source,kind,count FROM (SELECT a.source,a.kind,(SELECT COUNT(*) FROM catalog c WHERE c.source=a.source AND c.kind=a.kind AND c.generation=a.copies) AS count FROM active_catalog a WHERE a.copies IS NOT NULL) WHERE count>0") suspend fun copyCounts():List<CatalogCount>
    @Query("SELECT source,id FROM managed_catalog WHERE hidden=0 AND source IN (:sources) AND kind=:kind AND identityTitle=:title ORDER BY +source,+id")
    fun observeDetailVisibleKeys(kind:String,title:String,sources:List<String>):Flow<List<PhysicalCatalogKey>>

    @Query("SELECT v.source,v.id FROM managed_catalog v WHERE v.hidden=0 AND v.source IN (:sources) AND v.kind=:kind AND (v.identityTitle=:title OR EXISTS (SELECT 1 FROM logical_member m JOIN logical_publication p ON p.kind=m.kind AND p.identityTitle=m.identityTitle AND p.evidence=m.evidence JOIN logical_member r ON r.logicalId=m.logicalId AND r.kind=m.kind JOIN logical_publication q ON q.kind=r.kind AND q.identityTitle=r.identityTitle AND q.evidence=r.evidence WHERE m.source=v.source AND m.id=v.id AND m.kind=v.kind AND m.identityTitle=v.identityTitle AND r.source=:refSource AND r.id=:refId AND m.logicalId LIKE 'canonical:%' AND p.session=:session AND q.session=:session AND p.sourceScope=:scope AND q.sourceScope=:scope AND p.catalogStamp=("+ACTIVE_IDENTITY_STAMP+") AND q.catalogStamp=p.catalogStamp)) ORDER BY v.source,v.id")
    fun observeCanonicalDetailKeys(kind:String,title:String,sources:List<String>,refSource:String,refId:String,session:String,scope:String):Flow<List<PhysicalCatalogKey>>

    @Query("SELECT * FROM active_catalog ORDER BY source,kind") fun identityGenerations():Flow<List<ActiveCatalog>>
    @Query("SELECT * FROM active_catalog WHERE source IN (:sources) AND kind=:kind ORDER BY source")
    fun metadataGenerations(sources:List<String>,kind:String):Flow<List<ActiveCatalog>>
    @Query("SELECT source,id,title,kind,releaseDate FROM catalog WHERE source=:source AND generation=:generation AND kind=:kind AND (:after IS NULL OR id>:after) ORDER BY id LIMIT 512")
    suspend fun metadataIdentities(source:String,generation:String,kind:String,after:String?):List<MetadataFilterIdentity>
    @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun insertRows(rows:List<CatalogRow>)
    @Insert(onConflict=OnConflictStrategy.IGNORE) suspend fun insertRegions(rows:List<GroupRegion>)
    @Transaction suspend fun insert(rows:List<CatalogRow>) {
        if(rows.isEmpty())return
        insertRegions(rows.distinctBy{Triple(it.source,it.kind,it.category)}.map{
            GroupRegion(it.source,it.kind,it.category,RegionClassifier.classify(it.category))
        })
        insertRows(rows)
    }
    @Query("DELETE FROM group_regions WHERE source=:source") suspend fun deleteRegions(source:String)
    @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun insertGuide(rows:List<ProgrammeRow>)
    @Query("SELECT COALESCE(MAX(providerOrder)+1,0) FROM visible_catalog WHERE source=:source AND kind=:kind") suspend fun nextProviderOrder(source:String,kind:String):Long
    @Query("SELECT "+MEDIA_COLUMNS+" FROM visible_catalog WHERE source=:source AND kind='MOVIE' AND (:after IS NULL OR id>:after) ORDER BY id LIMIT 256")
    suspend fun movieIntegrityPage(source:String,after:String?):List<VisibleCatalog>
    @Query("SELECT generation FROM active_catalog WHERE source=:source AND kind='MOVIE'")
    suspend fun auditMovieGeneration(source:String):String?
    @Query("SELECT "+MEDIA_COLUMNS+" FROM visible_catalog WHERE source=:source AND kind='MOVIE' AND id=:id LIMIT 1")
    suspend fun auditMovieRow(source:String,id:String):VisibleCatalog?
    @Query("SELECT c.id FROM active_catalog a JOIN catalog c ON c.source=a.source AND c.kind=a.kind AND c.generation IN (a.generation,a.copies) WHERE a.source=:source AND a.kind=:kind") suspend fun activeIds(source:String,kind:String):List<String>
    @Query("SELECT id FROM visible_programmes WHERE source=:source") suspend fun activeGuideIds(source:String):List<String>
    @Query("INSERT OR IGNORE INTO catalog(source,generation,id,kind,title,category,epgId,seriesId,season,episode,hls,sealed,providerOrder,providerAdded,releaseDate,normalizedTitle,releaseYear,identityTitle,changeToken,streamKey) SELECT c.source,:gen,c.id,c.kind,c.title,c.category,c.epgId,c.seriesId,c.season,c.episode,c.hls,c.sealed,c.providerOrder,c.providerAdded,c.releaseDate,c.normalizedTitle,c.releaseYear,c.identityTitle,c.changeToken,c.streamKey FROM catalog c INNER JOIN active_catalog a ON c.source=a.source AND c.kind=a.kind AND c.generation=a.generation WHERE c.source=:source AND c.kind=:kind AND NOT EXISTS(SELECT 1 FROM catalog n WHERE n.source=c.source AND n.generation=:gen||'|copy' AND n.id=c.id)")
    suspend fun retainShown(source:String,gen:String,kind:String)
    @Query("INSERT OR IGNORE INTO catalog(source,generation,id,kind,title,category,epgId,seriesId,season,episode,hls,sealed,providerOrder,providerAdded,releaseDate,normalizedTitle,releaseYear,identityTitle,changeToken,streamKey) SELECT c.source,:gen||'|copy',c.id,c.kind,c.title,c.category,c.epgId,c.seriesId,c.season,c.episode,c.hls,c.sealed,c.providerOrder,c.providerAdded,c.releaseDate,c.normalizedTitle,c.releaseYear,c.identityTitle,c.changeToken,c.streamKey FROM catalog c INNER JOIN active_catalog a ON c.source=a.source AND c.kind=a.kind AND c.generation=a.copies WHERE c.source=:source AND c.kind=:kind AND NOT EXISTS(SELECT 1 FROM catalog n WHERE n.source=c.source AND n.generation=:gen AND n.id=c.id)")
    suspend fun retainCopies(source:String,gen:String,kind:String)
    @Transaction
    suspend fun retainActive(source:String,gen:String,kind:String){retainShown(source,gen,kind);retainCopies(source,gen,kind)}
    @Query("INSERT OR IGNORE INTO programmes(source,generation,id,channel,title,start,end,sealed,normalizedTitle) SELECT p.source,:gen,p.id,p.channel,p.title,p.start,p.end,p.sealed,p.normalizedTitle FROM programmes p INNER JOIN active_guide a ON p.source=a.source AND p.generation=a.generation WHERE p.source=:source")
    suspend fun retainActiveGuide(source:String,gen:String)
    @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun activate(row:ActiveCatalog)
    @Query("INSERT OR IGNORE INTO catalog_seen(source,id,firstSeen) SELECT source,id,:at FROM catalog WHERE source=:source AND generation IN (:gen,:gen||'|copy') AND kind=:kind") suspend fun recordSeen(source:String,gen:String,kind:String,at:Long?)
    @Query("DELETE FROM catalog_seen WHERE source=:source") suspend fun deleteSeen(source:String)
    @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun activateGuide(row:ActiveGuide)
    @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun progress(row:ImportProgress)
    @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun migrated(row:MigratedSource)
    @Query("SELECT EXISTS(SELECT 1 FROM migrated_sources WHERE source=:source)") suspend fun migrated(source:String):Boolean
    @Query("SELECT COUNT(*) FROM catalog WHERE source=:source AND generation IN (:gen,:gen||'|copy') AND kind=:kind") suspend fun stagedCount(source:String,gen:String,kind:String):Int
    @Query("SELECT COUNT(*) FROM catalog WHERE source=:source AND kind=:kind AND generation=:gen") suspend fun stagedRows(source:String,gen:String,kind:String):Int
    @Query("SELECT COUNT(*) FROM programmes WHERE source=:source AND generation=:gen") suspend fun stagedGuideCount(source:String,gen:String):Int
    @Query("DELETE FROM catalog WHERE source=:source AND kind=:kind AND generation NOT IN (:gen,:gen||'|copy')") suspend fun prune(source:String,kind:String,gen:String)
    @Query("DELETE FROM programmes WHERE source=:source AND generation!=:gen") suspend fun pruneGuide(source:String,gen:String)
    @Query("DELETE FROM catalog WHERE source=:source AND generation IN (:gen,:gen||'|copy') AND NOT EXISTS(SELECT 1 FROM active_catalog a WHERE a.source=catalog.source AND a.kind=catalog.kind AND catalog.generation IN (a.generation,a.copies))") suspend fun discard(source:String,gen:String)
    @Query("DELETE FROM programmes WHERE source=:source AND generation=:gen AND NOT EXISTS(SELECT 1 FROM active_guide a WHERE a.source=programmes.source AND a.generation=programmes.generation)") suspend fun discardGuide(source:String,gen:String)
    @Query("DELETE FROM catalog WHERE source=:source AND NOT EXISTS(SELECT 1 FROM active_catalog a WHERE a.source=catalog.source AND a.kind=catalog.kind AND catalog.generation IN (a.generation,a.copies))") suspend fun purgeAbandoned(source:String)
    @Query("DELETE FROM programmes WHERE source=:source AND NOT EXISTS(SELECT 1 FROM active_guide a WHERE a.source=programmes.source AND a.generation=programmes.generation)") suspend fun purgeAbandonedGuide(source:String)
    /** One count per active generation, from the index alone. */
    @Query("SELECT source,kind,count FROM (SELECT a.source,a.kind,(SELECT COUNT(*) FROM catalog c WHERE c.source=a.source AND c.kind=a.kind AND c.generation=a.generation) AS count FROM active_catalog a) WHERE count>0 ORDER BY source,kind") fun counts():Flow<List<CatalogCount>>
    @Query("SELECT source,COUNT(*) AS count FROM visible_programmes GROUP BY source") fun guideCounts():Flow<List<GuideCount>>
    @Query("SELECT * FROM import_progress") fun observeProgress():Flow<List<ImportProgress>>
    @Query("UPDATE import_progress SET phase='cancelled',message='Geannuleerd' WHERE source=:source AND phase='running'") suspend fun cancelRunning(source:String)
    @Query("UPDATE import_progress SET phase='interrupted',message='Vorige import onderbroken' WHERE source=:source AND phase='running'") suspend fun interrupt(source:String)
    @Query(METADATA_CTE + "SELECT " + MEDIA_COLUMNS + " FROM ordered_catalog WHERE hidden=0 AND source IN (:sources) AND kind=:kind AND ((:groupName='' AND :groupRegion='') OR category=:groupName) AND (:groupRegion='' OR country=:groupRegion) AND country NOT IN (:excludedRegions) AND (:navCountry IS NULL OR country=:navCountry) AND (:navCategory IS NULL OR category=:navCategory) AND " + SEARCH_MATCH + " AND (:yearFrom IS NULL OR releaseYear>=:yearFrom) AND (:yearTo IS NULL OR releaseYear<=:yearTo) AND (:addedAfter IS NULL OR (providerAdded>=:addedAfter AND providerAdded<=:addedBefore)) AND (:onlyFavorites=0 OR (hex(source)||':'||hex(kind)||':'||hex(id)) IN (SELECT hex(source)||':'||hex(kind)||':'||hex(id) FROM personal_library_entries WHERE profile=:profile AND collection='FAVORITE'))" + METADATA_WHERE + WATCH_WHERE + " ORDER BY " + CATALOG_ORDER) fun page(sources:List<String>,kind:String,groupName:String,search:String,onlyFavorites:Boolean,sort:String="TITLE_ASC",excludedRegions:List<String> = emptyList(),groupRegion:String="",yearFrom:Int?=null,yearTo:Int?=null,addedAfter:Long?=null,addedBefore:Long=Long.MAX_VALUE,normalizedSearch:String=SearchNormalizer.normalize(search),metadataKeys:KeyList?=null,navCountry:String?=null,navCategory:String?=null,watchMode:Int=0,watchTokens:String="",profile:String=DEFAULT_WATCH_PROFILE,queryTerms:String=SearchNormalizer.encodedTerms(search),searchAliasKeys:KeyList=KeyList.NONE):PagingSource<Int,VisibleCatalog>
    @Query(MANUAL_WINDOW_SQL) fun manualWindow(sources:List<String>,kind:String,groupName:String,search:String,onlyFavorites:Boolean,sort:String="TITLE_ASC",excludedRegions:List<String> = emptyList(),groupRegion:String="",yearFrom:Int?=null,yearTo:Int?=null,addedAfter:Long?=null,addedBefore:Long=Long.MAX_VALUE,normalizedSearch:String=SearchNormalizer.normalize(search),metadataKeys:KeyList?=null,navCountry:String?=null,navCategory:String?=null,watchMode:Int=0,watchTokens:String="",profile:String=DEFAULT_WATCH_PROFILE,queryTerms:String=SearchNormalizer.encodedTerms(search),searchAliasKeys:KeyList=KeyList.NONE,limit:Int,offset:Int):List<VisibleCatalog>
    @Query(METADATA_CTE + "SELECT " + MEDIA_COLUMNS + " FROM managed_catalog WHERE hidden=0 AND source IN (:sources) AND kind=:kind AND ((:groupName='' AND :groupRegion='') OR category=:groupName) AND (:groupRegion='' OR country=:groupRegion) AND country NOT IN (:excludedRegions) AND (:navCountry IS NULL OR country=:navCountry) AND (:navCategory IS NULL OR category=:navCategory) AND " + SEARCH_MATCH + " AND (:yearFrom IS NULL OR releaseYear>=:yearFrom) AND (:yearTo IS NULL OR releaseYear<=:yearTo) AND (:addedAfter IS NULL OR (providerAdded>=:addedAfter AND providerAdded<=:addedBefore)) AND (:onlyFavorites=0 OR (hex(source)||':'||hex(kind)||':'||hex(id)) IN (SELECT hex(source)||':'||hex(kind)||':'||hex(id) FROM personal_library_entries WHERE profile=:profile AND collection='FAVORITE'))" + METADATA_WHERE + WATCH_WHERE + " ORDER BY " + PHYSICAL_ORDER) fun physicalPage(sources:List<String>,kind:String,groupName:String,search:String,onlyFavorites:Boolean,sort:String="TITLE_ASC",excludedRegions:List<String> = emptyList(),groupRegion:String="",yearFrom:Int?=null,yearTo:Int?=null,addedAfter:Long?=null,addedBefore:Long=Long.MAX_VALUE,normalizedSearch:String=SearchNormalizer.normalize(search),metadataKeys:KeyList?=null,navCountry:String?=null,navCategory:String?=null,watchMode:Int=0,watchTokens:String="",profile:String=DEFAULT_WATCH_PROFILE,queryTerms:String=SearchNormalizer.encodedTerms(search),searchAliasKeys:KeyList=KeyList.NONE):PagingSource<Int,VisibleCatalog>
    @Query(PHYSICAL_WINDOW_SQL) fun physicalWindow(sources:List<String>,kind:String,groupName:String,search:String,onlyFavorites:Boolean,sort:String="TITLE_ASC",excludedRegions:List<String> = emptyList(),groupRegion:String="",yearFrom:Int?=null,yearTo:Int?=null,addedAfter:Long?=null,addedBefore:Long=Long.MAX_VALUE,normalizedSearch:String=SearchNormalizer.normalize(search),metadataKeys:KeyList?=null,navCountry:String?=null,navCategory:String?=null,watchMode:Int=0,watchTokens:String="",profile:String=DEFAULT_WATCH_PROFILE,queryTerms:String=SearchNormalizer.encodedTerms(search),searchAliasKeys:KeyList=KeyList.NONE,limit:Int,offset:Int):List<VisibleCatalog>
    @Query(METADATA_CTE + "SELECT COUNT(*) FROM managed_catalog WHERE hidden=0 AND source IN (:sources) AND kind=:kind AND ((:groupName='' AND :groupRegion='') OR category=:groupName) AND (:groupRegion='' OR country=:groupRegion) AND country NOT IN (:excludedRegions) AND (:navCountry IS NULL OR country=:navCountry) AND (:navCategory IS NULL OR category=:navCategory) AND " + SEARCH_MATCH + " AND (:yearFrom IS NULL OR releaseYear>=:yearFrom) AND (:yearTo IS NULL OR releaseYear<=:yearTo) AND (:addedAfter IS NULL OR (providerAdded>=:addedAfter AND providerAdded<=:addedBefore)) AND (:onlyFavorites=0 OR (hex(source)||':'||hex(kind)||':'||hex(id)) IN (SELECT hex(source)||':'||hex(kind)||':'||hex(id) FROM personal_library_entries WHERE profile=:profile AND collection='FAVORITE'))" + METADATA_WHERE + WATCH_WHERE) fun resultCount(sources:List<String>,kind:String,groupName:String,search:String,onlyFavorites:Boolean,excludedRegions:List<String> = emptyList(),groupRegion:String="",yearFrom:Int?=null,yearTo:Int?=null,addedAfter:Long?=null,addedBefore:Long=Long.MAX_VALUE,normalizedSearch:String=SearchNormalizer.normalize(search),metadataKeys:KeyList?=null,navCountry:String?=null,navCategory:String?=null,watchMode:Int=0,watchTokens:String="",profile:String=DEFAULT_WATCH_PROFILE,queryTerms:String=SearchNormalizer.encodedTerms(search),searchAliasKeys:KeyList=KeyList.NONE):Flow<Int>
    @Query("SELECT DISTINCT category FROM managed_catalog WHERE hidden=0 AND source IN (:sources) AND kind=:kind AND category!='' ORDER BY category COLLATE NOCASE") fun groups(sources:List<String>,kind:String):Flow<List<String>>
    @Query("SELECT category,COUNT(*) AS count FROM ordered_catalog WHERE hidden=0 AND source IN (:sources) AND kind=:kind AND category!='' GROUP BY category ORDER BY CASE WHEN :manual=1 AND MIN(countryRank) IS NULL THEN 1 ELSE 0 END, CASE WHEN :manual=1 THEN MIN(countryRank) END, CASE WHEN :manual=1 THEN MIN(country) END, CASE WHEN :manual=1 AND MIN(groupRank) IS NULL THEN 1 ELSE 0 END, CASE WHEN :manual=1 THEN MIN(groupRank) END,category COLLATE NOCASE,category") fun groupCounts(sources:List<String>,kind:String,manual:Boolean=false):Flow<List<GroupCount>>
    @Query("SELECT country,category,COUNT(*) AS count FROM ordered_catalog WHERE hidden=0 AND source IN (:sources) AND kind=:kind GROUP BY country,category ORDER BY CASE WHEN :manual=1 AND MIN(countryRank) IS NULL THEN 1 ELSE 0 END, CASE WHEN :manual=1 THEN MIN(countryRank) END,country, CASE WHEN :manual=1 AND MIN(groupRank) IS NULL THEN 1 ELSE 0 END, CASE WHEN :manual=1 THEN MIN(groupRank) END,category COLLATE NOCASE,category") fun browseGroups(sources:List<String>,kind:String,manual:Boolean=false):Flow<List<BrowseGroup>>
    @Query("SELECT " + MEDIA_COLUMNS + " FROM managed_catalog WHERE hidden=0 AND source IN (:sources) AND kind=:kind AND identityTitle=:normalizedTitle ORDER BY +source,+id LIMIT 100")
    suspend fun detailCandidates(sources:List<String>,kind:String,normalizedTitle:String):List<VisibleCatalog>
    /** Titles that start like this one, the shortest first: a provider puts its labels behind the name. */
    @Query("SELECT " + MEDIA_COLUMNS + " FROM managed_catalog WHERE hidden=0 AND source IN (:sources) AND kind=:kind AND identityTitle>=:from AND identityTitle<:until ORDER BY length(identityTitle),+source,+id LIMIT 100")
    suspend fun titlesFrom(sources:List<String>,kind:String,from:String,until:String):List<VisibleCatalog>
    @Query("SELECT * FROM visible_catalog WHERE source=:source AND kind='EPISODE' AND seriesId=:id ORDER BY season,episode,title") suspend fun episodes(source:String,id:String):List<VisibleCatalog>
    @Query("SELECT "+MEDIA_COLUMNS+" FROM managed_catalog WHERE hidden=0 AND source=:source AND kind='EPISODE' AND seriesId=:id ORDER BY season,episode,title")
    suspend fun playableEpisodes(source:String,id:String):List<VisibleCatalog>
    @Query("SELECT DISTINCT c.epgId FROM active_catalog a JOIN catalog c ON c.source=a.source AND c.kind=a.kind AND c.generation IN (a.generation,a.copies) WHERE a.source=:source AND a.kind='TV' AND c.epgId!=''") suspend fun channelIds(source:String):List<String>
    @Query(GUIDE_HEAD+"managed_catalog c"+GUIDE_WHERE+PHYSICAL_ORDER) fun guidePage(sources:List<String>,search:String,start:Long,end:Long,excludedRegions:List<String> = emptyList(),groupName:String="",groupRegion:String="",onlyFavorites:Boolean=false,sort:String="TITLE_ASC",navCountry:String?=null,navCategory:String?=null,addedAfter:Long?=null,addedBefore:Long=Long.MAX_VALUE,profile:String=DEFAULT_WATCH_PROFILE,normalizedSearch:String=SearchNormalizer.normalize(search),queryTerms:String=SearchNormalizer.encodedTerms(search)):PagingSource<Int,VisibleCatalog>
    /** The ranks cost a join for every channel, so only the manual order reads them. */
    @Query(GUIDE_HEAD+"ordered_catalog c"+GUIDE_WHERE+CATALOG_ORDER) fun guidePageManual(sources:List<String>,search:String,start:Long,end:Long,excludedRegions:List<String> = emptyList(),groupName:String="",groupRegion:String="",onlyFavorites:Boolean=false,sort:String="TITLE_ASC",navCountry:String?=null,navCategory:String?=null,addedAfter:Long?=null,addedBefore:Long=Long.MAX_VALUE,profile:String=DEFAULT_WATCH_PROFILE,normalizedSearch:String=SearchNormalizer.normalize(search),queryTerms:String=SearchNormalizer.encodedTerms(search)):PagingSource<Int,VisibleCatalog>
    /** Films and series whose own title equals one of [titles]; the caller judges year, length and episode. */
    @Query("SELECT " + MEDIA_COLUMNS + " FROM managed_catalog WHERE hidden=0 AND source IN (:sources) AND kind IN ('MOVIE','SERIES') AND identityTitle IN (:titles) ORDER BY +kind,+source,+id LIMIT 200")
    suspend fun titlesInCatalog(sources:List<String>,titles:List<String>):List<VisibleCatalog>
    /** What is on now or comes up, once per name with the first time that it is on. [channelTitle]: where. */
    @Query(SEARCH_TERMS_CTE+" SELECT p.source,p.generation,p.id,p.channel,p.title,MIN(p.start) AS start,p.end,p.sealed,p.normalizedTitle,c.id AS channelId,c.title AS channelTitle FROM managed_catalog c INNER JOIN visible_programmes p ON p.source=c.source AND p.channel=c.epgId WHERE c.hidden=0 AND c.source IN (:sources) AND c.kind='TV' AND c.epgId!='' AND p.end>:now AND p.start<:until AND (instr(p.normalizedTitle,:normalizedSearch)>0 OR NOT EXISTS(SELECT 1 FROM search_terms WHERE term!='' AND instr(p.normalizedTitle,term)=0)) GROUP BY p.normalizedTitle ORDER BY 6 LIMIT 300")
    suspend fun programmesNamed(sources:List<String>,normalizedSearch:String,queryTerms:String,now:Long,until:Long):List<FoundProgramme>
    /** Another value after every change in what is hidden. */
    @Query("SELECT (SELECT COUNT(*)||':'||COALESCE(SUM(rowid*(hidden+1)),0) FROM visibility_rules)||'/'||(SELECT COUNT(*)||':'||COALESCE(SUM(rowid),0) FROM country_overrides)") suspend fun visibilityStamp():String
    /** When the hits of a search are on, over all channels of the guide. A channel found by its name counts for the whole day. */
    @Query(SEARCH_TERMS_CTE+" SELECT DISTINCT CASE WHEN "+GUIDE_NAME+" THEN :start ELSE p.start END AS start,CASE WHEN "+GUIDE_NAME+" THEN :end ELSE p.end END AS `end` FROM managed_catalog c INNER JOIN visible_programmes p ON p.source=c.source AND p.channel=c.epgId"+GUIDE_CHANNELS+" AND p.end>:start AND p.start<:end AND :search!='' AND ("+GUIDE_NAME+" OR instr(p.normalizedTitle,:normalizedSearch)>0 OR NOT EXISTS(SELECT 1 FROM search_terms WHERE term!='' AND instr(p.normalizedTitle,term)=0))")
    fun guideHitTimes(sources:List<String>,search:String,start:Long,end:Long,excludedRegions:List<String> = emptyList(),groupName:String="",groupRegion:String="",onlyFavorites:Boolean=false,navCountry:String?=null,navCategory:String?=null,addedAfter:Long?=null,addedBefore:Long=Long.MAX_VALUE,profile:String=DEFAULT_WATCH_PROFILE,normalizedSearch:String=SearchNormalizer.normalize(search),queryTerms:String=SearchNormalizer.encodedTerms(search)):Flow<List<GuideSpan>>
    @Query("SELECT * FROM visible_programmes WHERE source=:source AND channel=:channel AND end>:start AND start<:end ORDER BY start") fun programmes(source:String,channel:String,start:Long,end:Long):Flow<List<VisibleProgramme>>
    @Query("SELECT * FROM visible_programmes WHERE source=:source AND channel=:channel AND end>:now AND start<=:now ORDER BY start DESC LIMIT 1") fun current(source:String,channel:String,now:Long):Flow<VisibleProgramme?>
    @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun setVisibility(rule:VisibilityRule)
    @Query("DELETE FROM visibility_rules WHERE source=:source AND kind=:kind AND scope=:scope AND target=:target") suspend fun clearVisibility(source:String,kind:String,scope:String,target:String)
    @Query("SELECT * FROM visibility_rules WHERE source=:source AND kind=:kind") fun visibilityRules(source:String,kind:String):Flow<List<VisibilityRule>>
    @Query("DELETE FROM visibility_rules WHERE source=:source") suspend fun deleteVisibility(source:String)
    @Query("DELETE FROM visibility_rules WHERE source=:source AND kind=:kind") suspend fun resetVisibility(source:String,kind:String)
    @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun setCountryOverride(rule:CountryOverride)
    @Query("DELETE FROM country_overrides WHERE source=:source AND kind=:kind AND category=:category") suspend fun clearCountryOverride(source:String,kind:String,category:String)
    @Query("DELETE FROM country_overrides WHERE source=:source") suspend fun deleteCountryOverrides(source:String)
    @Query("DELETE FROM country_overrides WHERE source=:source AND kind=:kind") suspend fun resetCountryOverrides(source:String,kind:String)
    @Query("SELECT country,category,COUNT(*) AS count,SUM(hidden) AS hiddenCount FROM ordered_catalog WHERE source=:source AND kind=:kind GROUP BY country,category ORDER BY CASE WHEN MIN(countryRank) IS NULL THEN 1 ELSE 0 END,MIN(countryRank),country,CASE WHEN MIN(groupRank) IS NULL THEN 1 ELSE 0 END,MIN(groupRank),category COLLATE NOCASE,category") fun managedGroups(source:String,kind:String):Flow<List<ManagedGroup>>
    @Query("SELECT " + MEDIA_COLUMNS + ",country,hidden FROM ordered_catalog WHERE source=:source AND kind=:kind AND (:country='' OR country=:country) AND (:category IS NULL OR category=:category) AND (:search='' OR instr(lower(title),lower(:search))>0) AND (:hiddenOnly=0 OR hidden=1) ORDER BY " + GROUP_ORDER + "," + ITEM_ORDER) fun managedPage(source:String,kind:String,country:String,category:String?,search:String,hiddenOnly:Boolean):PagingSource<Int,ManagedCatalog>
    @Query("SELECT COUNT(*) FROM managed_catalog WHERE source=:source AND kind=:kind AND hidden=1") fun hiddenCount(source:String,kind:String):Flow<Int>
    @Query("INSERT OR IGNORE INTO manual_order(source,kind,scope,category,target) SELECT :source,:kind,'COUNTRY','',country FROM classified_catalog WHERE source=:source AND kind=:kind GROUP BY country ORDER BY country") suspend fun seedCountryOrder(source:String,kind:String)
    @Query("SELECT country FROM classified_catalog WHERE source=:source AND kind=:kind AND category=:groupName LIMIT 1") suspend fun countryForGroup(source:String,kind:String,groupName:String):String?
    @Query("INSERT OR IGNORE INTO manual_order(source,kind,scope,category,target) SELECT :source,:kind,'GROUP','',category FROM visible_catalog WHERE source=:source AND kind=:kind GROUP BY category ORDER BY category COLLATE NOCASE,category") suspend fun seedGroupOrder(source:String,kind:String)
    @Query("INSERT OR IGNORE INTO manual_order(source,kind,scope,category,target) SELECT :source,:kind,'ITEM',:category,id FROM visible_catalog WHERE source=:source AND kind=:kind AND category=:category ORDER BY CASE WHEN providerOrder IS NULL THEN 1 ELSE 0 END,providerOrder,title COLLATE NOCASE,id") suspend fun seedItemOrder(source:String,kind:String,category:String)
    @Query("SELECT COALESCE(position,seq) FROM manual_order WHERE source=:source AND kind=:kind AND scope=:scope AND category=:category AND target=:target") suspend fun manualRank(source:String,kind:String,scope:String,category:String,target:String):Long?
    @Query("SELECT MIN(COALESCE(r.position,r.seq)) FROM manual_order r WHERE r.source=:source AND r.kind=:kind AND r.scope=:scope AND r.category=:category AND EXISTS (SELECT 1 FROM classified_catalog v WHERE v.source=r.source AND v.kind=r.kind AND ((r.scope='COUNTRY' AND v.country=r.target) OR (r.scope='GROUP' AND v.category=r.target AND v.country=:country) OR (r.scope='ITEM' AND v.category=r.category AND v.id=r.target)))") suspend fun minManualRank(source:String,kind:String,scope:String,category:String,country:String):Long?
    @Query("SELECT target FROM manual_order r WHERE r.source=:source AND r.kind=:kind AND r.scope=:scope AND r.category=:category AND ((:up=1 AND COALESCE(r.position,r.seq)<:rank) OR (:up=0 AND COALESCE(r.position,r.seq)>:rank)) AND EXISTS (SELECT 1 FROM classified_catalog v WHERE v.source=r.source AND v.kind=r.kind AND ((r.scope='COUNTRY' AND v.country=r.target) OR (r.scope='GROUP' AND v.category=r.target AND v.country=:country) OR (r.scope='ITEM' AND v.category=r.category AND v.id=r.target))) ORDER BY CASE WHEN :up=1 THEN COALESCE(r.position,r.seq) END DESC,CASE WHEN :up=0 THEN COALESCE(r.position,r.seq) END ASC LIMIT 1") suspend fun manualNeighbor(source:String,kind:String,scope:String,category:String,rank:Long,up:Boolean,country:String):String?
    @Query("UPDATE manual_order SET position=:rank WHERE source=:source AND kind=:kind AND scope=:scope AND category=:category AND target=:target") suspend fun updateManualRank(source:String,kind:String,scope:String,category:String,target:String,rank:Long)
    @Query("DELETE FROM manual_order WHERE source=:source AND kind=:kind") suspend fun resetManualOrder(source:String,kind:String)
    @Query("DELETE FROM manual_order WHERE source=:source") suspend fun deleteManualOrder(source:String)
    @Insert(onConflict=OnConflictStrategy.IGNORE) suspend fun favorite(row:FavoriteRow)
    @Query("DELETE FROM favorites WHERE id=:id") suspend fun unfavorite(id:String)
    @Query("SELECT id FROM favorites") fun observeFavorites():Flow<List<String>>
    @Query("DELETE FROM catalog WHERE source=:source") suspend fun deleteCatalog(source:String)
    @Query("DELETE FROM active_catalog WHERE source=:source") suspend fun deleteActive(source:String)
    @Query("DELETE FROM programmes WHERE source=:source") suspend fun deleteGuide(source:String)
    @Query("DELETE FROM active_guide WHERE source=:source") suspend fun deleteActiveGuide(source:String)
    /** The failure of an earlier synchronization as a whole says nothing any more once a new one reads the catalog. */
    @Query("DELETE FROM import_progress WHERE source=:source AND kind='IMPORT'") suspend fun forgetFailure(source:String)
    @Query("DELETE FROM import_progress WHERE source=:source") suspend fun deleteProgress(source:String)
    @Query("DELETE FROM migrated_sources WHERE source=:source") suspend fun deleteMigration(source:String)
}

@Database(entities=[CatalogRow::class,ActiveCatalog::class,ProgrammeRow::class,ActiveGuide::class,ImportProgress::class,MigratedSource::class,FavoriteRow::class,CatalogSeen::class,VisibilityRule::class,CountryOverride::class,ManualRank::class,GroupRegion::class,LogicalMediaCheckpoint::class,LogicalMember::class,PendingIdentity::class,LogicalPublication::class,LogicalReview::class,PosterEvidenceRow::class,WatchProgressRow::class,LibraryEntryRow::class,LibraryMigrationRow::class,TimelineCommit::class,TimelineEvent::class,TimelineCursor::class,BundleRevisionRow::class,MediaCollectionRow::class,MediaCollectionSourceRow::class,ExternalListRow::class,ExternalItemRow::class,ExternalTitleRow::class,ExternalLinkRow::class,ExternalDecisionRow::class,ExternalWatchRow::class,SwipeSessionRow::class,SwipeCandidateRow::class,SwipeVoteRow::class,ExternalScheduleRow::class,ExternalEpisodeRow::class,ExternalSeriesRow::class,ExternalSeriesItemRow::class,ExternalSeriesCheckRow::class,SeriesEditRow::class],views=[VisibleCatalog::class,VisibleProgramme::class,ClassifiedCatalog::class,ManagedCatalog::class,OrderedCatalog::class],version=22,exportSchema=false)
@TypeConverters(KeyListConverter::class)
abstract class CatalogDb:RoomDatabase() {
    internal val readers=CatalogReaders()
    internal val changes=ListWatch(this)
    override fun close(){readers.close();super.close()}
    abstract fun collections():CollectionDao
    abstract fun schedules():ScheduleDao
    abstract fun filmSeries():FilmSeriesDao
    abstract fun catalog():CatalogDao
    abstract fun identityIndex():ProgressiveIdentityDao
    abstract fun watchProgress():WatchProgressDao
    abstract fun personalLibrary():PersonalLibraryDao
    abstract fun timeline():CatalogTimelineDao
    abstract fun bundleRevisions():BundleRevisionDao
    companion object {
        val MIGRATION_1_2=object:Migration(1,2){
            override fun migrate(db:SupportSQLiteDatabase) {
                db.execSQL("DROP VIEW IF EXISTS visible_catalog")
                db.execSQL("ALTER TABLE catalog ADD COLUMN providerOrder INTEGER")
                db.execSQL("ALTER TABLE catalog ADD COLUMN providerAdded INTEGER")
                db.execSQL("ALTER TABLE catalog ADD COLUMN releaseDate INTEGER")
                db.execSQL("CREATE TABLE IF NOT EXISTS `catalog_seen` (`source` TEXT NOT NULL, `id` TEXT NOT NULL, `firstSeen` INTEGER, PRIMARY KEY(`source`, `id`))")
                // Existing committed records predate the new tracking feature: their first-seen date is unknown.
                db.execSQL("INSERT OR IGNORE INTO catalog_seen(source,id,firstSeen) SELECT c.source,c.id,NULL FROM catalog c INNER JOIN active_catalog a ON c.source=a.source AND c.kind=a.kind AND c.generation=a.generation")
                db.execSQL("CREATE VIEW `visible_catalog` AS "+VISIBLE_CATALOG_SQL)
            }
        }
        private fun createRegionTable(db:SupportSQLiteDatabase) {
            db.execSQL("CREATE TABLE IF NOT EXISTS `group_regions` (`source` TEXT NOT NULL,`kind` TEXT NOT NULL,`category` TEXT NOT NULL,`country` TEXT NOT NULL,PRIMARY KEY(`source`,`kind`,`category`))")
        }
        val MIGRATION_2_3=object:Migration(2,3){
            override fun migrate(db:SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `visibility_rules` (`source` TEXT NOT NULL,`kind` TEXT NOT NULL,`scope` TEXT NOT NULL,`target` TEXT NOT NULL,`hidden` INTEGER NOT NULL,PRIMARY KEY(`source`,`kind`,`scope`,`target`))")
                db.execSQL("CREATE TABLE IF NOT EXISTS `country_overrides` (`source` TEXT NOT NULL,`kind` TEXT NOT NULL,`category` TEXT NOT NULL,`country` TEXT NOT NULL,PRIMARY KEY(`source`,`kind`,`category`))")
                createRegionTable(db)
                db.execSQL("CREATE VIEW `classified_catalog` AS "+CLASSIFIED_SQL)
                db.execSQL("CREATE VIEW `managed_catalog` AS "+MANAGED_SQL)
            }
        }
        val MIGRATION_3_4=object:Migration(3,4){
            override fun migrate(db:SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `manual_order` (`seq` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,`source` TEXT NOT NULL,`kind` TEXT NOT NULL,`scope` TEXT NOT NULL,`category` TEXT NOT NULL,`target` TEXT NOT NULL,`position` INTEGER)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_manual_order_source_kind_scope_category_target` ON `manual_order` (`source`,`kind`,`scope`,`category`,`target`)")
                db.execSQL("CREATE VIEW `ordered_catalog` AS "+ORDERED_SQL)
            }
        }
        val MIGRATION_4_5=object:Migration(4,5){
            override fun migrate(db:SupportSQLiteDatabase) {
                db.execSQL("DROP VIEW IF EXISTS ordered_catalog")
                db.execSQL("DROP VIEW IF EXISTS managed_catalog")
                db.execSQL("DROP VIEW IF EXISTS classified_catalog")
                createRegionTable(db)
                // Classify distinct existing groups once, without decoding media or requiring a resync.
                db.query("SELECT DISTINCT source,kind,category FROM catalog").use { groups ->
                    while(groups.moveToNext()){
                        val source=groups.getString(0)
                        val kind=groups.getString(1)
                        val category=groups.getString(2)
                        db.execSQL("INSERT OR REPLACE INTO group_regions(source,kind,category,country) VALUES(?,?,?,?)",arrayOf(source,kind,category,RegionClassifier.classify(category)))
                    }
                }
                db.execSQL("CREATE VIEW `classified_catalog` AS "+CLASSIFIED_SQL)
                db.execSQL("CREATE VIEW `managed_catalog` AS "+MANAGED_SQL)
                db.execSQL("CREATE VIEW `ordered_catalog` AS "+ORDERED_SQL)
            }
        }
        val MIGRATION_5_6=object:Migration(5,6){
            override fun migrate(db:SupportSQLiteDatabase) {
                // Both existing title columns are already local, unencrypted display metadata.
                // Keep original titles, encrypted payloads, active generations and existing IDs intact.
                for(table in listOf("catalog","programmes")){
                    db.execSQL("ALTER TABLE "+table+" ADD COLUMN normalizedTitle TEXT NOT NULL DEFAULT ''")
                    val update=db.compileStatement("UPDATE "+table+" SET normalizedTitle=? WHERE source=? AND generation=? AND id=?")
                    try {
                        // Keyset over rowid avoids a large materialized result and mutation of an open cursor.
                        var last=0L
                        while(true){
                            val batch=mutableListOf<Pair<Long,List<String>>>()
                            db.query("SELECT rowid,source,generation,id,title FROM "+table+" WHERE rowid>? ORDER BY rowid LIMIT 500",arrayOf(last)).use { rows->
                                while(rows.moveToNext())batch.add(rows.getLong(0) to listOf(rows.getString(1),rows.getString(2),rows.getString(3),rows.getString(4)))
                            }
                            if(batch.isEmpty())break
                            for((rowId,fields) in batch){
                                update.bindString(1,SearchNormalizer.normalize(fields[3]))
                                update.bindString(2,fields[0]);update.bindString(3,fields[1]);update.bindString(4,fields[2])
                                update.executeUpdateDelete()
                                last=rowId
                            }
                        }
                    }finally{update.close()}
                }
            }
        }
        val MIGRATION_6_7=object:Migration(6,7){
            override fun migrate(db:SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE catalog ADD COLUMN releaseYear INTEGER")
                val update=db.compileStatement("UPDATE catalog SET releaseYear=? WHERE rowid=?")
                try {
                    var last=0L
                    while(true){
                        val batch=mutableListOf<Pair<Long,Int?>>()
                        db.query("SELECT rowid,kind,title,releaseDate FROM catalog WHERE rowid>? ORDER BY rowid LIMIT 500",arrayOf(last)).use { rows->
                            while(rows.moveToNext())batch.add(rows.getLong(0) to catalogReleaseYear(rows.getString(1),rows.getString(2),if(rows.isNull(3))null else rows.getLong(3)))
                        }
                        if(batch.isEmpty())break
                        for((rowId,year) in batch){
                            if(year==null)update.bindNull(1) else update.bindLong(1,year.toLong())
                            update.bindLong(2,rowId);update.executeUpdateDelete();last=rowId
                        }
                    }
                }finally{update.close()}
            }
        }
        val MIGRATION_7_8=object:Migration(7,8){
            override fun migrate(db:SupportSQLiteDatabase){
                db.execSQL("ALTER TABLE catalog ADD COLUMN identityTitle TEXT NOT NULL DEFAULT ''")
                val update=db.compileStatement("UPDATE catalog SET identityTitle=?,releaseYear=? WHERE rowid=?")
                try{
                    var last=0L
                    while(true){
                        val batch=mutableListOf<Pair<Long,MediaIdentity>>()
                        db.query("SELECT rowid,kind,title,releaseDate FROM catalog WHERE rowid>? ORDER BY rowid LIMIT 500",arrayOf(last)).use{rows->
                            while(rows.moveToNext())batch.add(rows.getLong(0) to mediaIdentity(rows.getString(1),rows.getString(2),if(rows.isNull(3))null else rows.getLong(3)))
                        }
                        if(batch.isEmpty())break
                        for((rowId,identity) in batch){
                            update.bindString(1,identity.key)
                            if(identity.year==null)update.bindNull(2) else update.bindLong(2,identity.year.toLong())
                            update.bindLong(3,rowId);update.executeUpdateDelete();last=rowId
                        }
                    }
                }finally{update.close()}
                db.execSQL("CREATE INDEX IF NOT EXISTS index_catalog_kind_identityTitle ON catalog(kind,identityTitle)")
            }
        }
        val MIGRATION_8_9=object:Migration(8,9){
            override fun migrate(db:SupportSQLiteDatabase){
                db.execSQL("CREATE TABLE IF NOT EXISTS logical_media (kind TEXT NOT NULL,identityTitle TEXT NOT NULL,evidence TEXT NOT NULL,algorithm INTEGER NOT NULL,examined INTEGER NOT NULL,related INTEGER NOT NULL,checkedAt INTEGER NOT NULL,oversized INTEGER NOT NULL,PRIMARY KEY(kind,identityTitle))")
                db.execSQL("CREATE TABLE IF NOT EXISTS logical_member (source TEXT NOT NULL,id TEXT NOT NULL,kind TEXT NOT NULL,identityTitle TEXT NOT NULL,logicalId TEXT NOT NULL,confidence TEXT NOT NULL,evidence TEXT NOT NULL,PRIMARY KEY(source,id,kind))")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_logical_member_kind_identityTitle ON logical_member(kind,identityTitle)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_logical_member_logicalId ON logical_member(logicalId)")
                db.execSQL("CREATE TABLE IF NOT EXISTS pending_identity (kind TEXT NOT NULL,identityTitle TEXT NOT NULL,priority INTEGER NOT NULL,queuedAt INTEGER NOT NULL,PRIMARY KEY(kind,identityTitle))")
            }
        }
        val MIGRATION_9_10=object:Migration(9,10){
            override fun migrate(db:SupportSQLiteDatabase){
                db.execSQL("CREATE TABLE IF NOT EXISTS logical_publication (kind TEXT NOT NULL,identityTitle TEXT NOT NULL,evidence TEXT NOT NULL,session TEXT NOT NULL,catalogStamp TEXT NOT NULL,sourceScope TEXT NOT NULL,PRIMARY KEY(kind,identityTitle))")
                db.execSQL("CREATE TABLE IF NOT EXISTS logical_review (kind TEXT NOT NULL,identityTitle TEXT NOT NULL,leftKey TEXT NOT NULL,rightKey TEXT NOT NULL,leftSource TEXT NOT NULL,rightSource TEXT NOT NULL,leftEvidence TEXT NOT NULL,rightEvidence TEXT NOT NULL,decision TEXT NOT NULL,PRIMARY KEY(kind,identityTitle,leftKey,rightKey))")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_logical_review_leftSource ON logical_review(leftSource)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_logical_review_rightSource ON logical_review(rightSource)")
            }
        }
        val MIGRATION_10_11=object:Migration(10,11){
            override fun migrate(db:SupportSQLiteDatabase){
                db.execSQL("ALTER TABLE logical_publication ADD COLUMN publishedAt INTEGER NOT NULL DEFAULT 0")
            }
        }
        val MIGRATION_11_12=object:Migration(11,12){
            override fun migrate(db:SupportSQLiteDatabase){
                db.execSQL("CREATE TABLE IF NOT EXISTS logical_poster (source TEXT NOT NULL,kind TEXT NOT NULL,id TEXT NOT NULL,generation TEXT NOT NULL,locator TEXT NOT NULL,algorithm INTEGER NOT NULL,sealed BLOB NOT NULL,PRIMARY KEY(source,kind,id))")
            }
        }
        val MIGRATION_12_13=object:Migration(12,13){
            override fun migrate(db:SupportSQLiteDatabase){
                db.execSQL("CREATE TABLE IF NOT EXISTS watch_progress (profile TEXT NOT NULL,physicalKey TEXT NOT NULL,sealed BLOB NOT NULL,PRIMARY KEY(profile,physicalKey))")
            }
        }
        val MIGRATION_13_14=object:Migration(13,14){
            override fun migrate(db:SupportSQLiteDatabase){
                db.execSQL("CREATE TABLE IF NOT EXISTS personal_library_entries (profile TEXT NOT NULL,collection TEXT NOT NULL,source TEXT NOT NULL,kind TEXT NOT NULL,id TEXT NOT NULL,PRIMARY KEY(profile,collection,source,kind,id))")
                db.execSQL("CREATE TABLE IF NOT EXISTS personal_library_migrations (name TEXT NOT NULL,PRIMARY KEY(name))")
            }
        }
        val MIGRATION_14_15=object:Migration(14,15){
            override fun migrate(db:SupportSQLiteDatabase){
                db.execSQL("ALTER TABLE catalog ADD COLUMN changeToken TEXT")
                db.execSQL("CREATE TABLE IF NOT EXISTS catalog_timeline_commits (source TEXT NOT NULL,kind TEXT NOT NULL,generation TEXT NOT NULL,observedAt INTEGER NOT NULL,portion INTEGER NOT NULL,baseline INTEGER NOT NULL,available INTEGER NOT NULL,added INTEGER NOT NULL,reappeared INTEGER NOT NULL,changed INTEGER NOT NULL,removed INTEGER NOT NULL,PRIMARY KEY(source,kind,generation))")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_catalog_timeline_commits_observedAt ON catalog_timeline_commits(observedAt)")
                db.execSQL("CREATE TABLE IF NOT EXISTS catalog_timeline_events (source TEXT NOT NULL,kind TEXT NOT NULL,generation TEXT NOT NULL,id TEXT NOT NULL,observedAt INTEGER NOT NULL,action TEXT NOT NULL,title TEXT NOT NULL,category TEXT NOT NULL,identityTitle TEXT NOT NULL,providerAdded INTEGER,titleHint INTEGER NOT NULL,PRIMARY KEY(source,kind,generation,id))")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_catalog_timeline_events_observedAt ON catalog_timeline_events(observedAt)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_catalog_timeline_events_source_kind_action_observedAt ON catalog_timeline_events(source,kind,action,observedAt)")
                db.execSQL("CREATE TABLE IF NOT EXISTS catalog_timeline_cursor (source TEXT NOT NULL,kind TEXT NOT NULL,fullAt INTEGER NOT NULL,PRIMARY KEY(source,kind))")
            }
        }
        val MIGRATION_15_16=object:Migration(15,16){
            override fun migrate(db:SupportSQLiteDatabase){
                db.execSQL("CREATE TABLE IF NOT EXISTS bundle_revisions (kind TEXT NOT NULL,logicalId TEXT NOT NULL,revision INTEGER NOT NULL,fingerprint TEXT,retired INTEGER NOT NULL,PRIMARY KEY(kind,logicalId))")
            }
        }
        val MIGRATION_16_17=COLLECTION_MIGRATION
        val MIGRATION_17_18=SCHEDULE_MIGRATION
        val MIGRATION_18_19=FILM_SERIES_MIGRATION
        val MIGRATION_19_20=SERIES_EDIT_MIGRATION
        /** Indexes only, no row changes. A lookup by title read every row of its source, because no index held source and title together. */
        val MIGRATION_20_21=object:Migration(20,21){
            override fun migrate(db:SupportSQLiteDatabase){
                db.execSQL("CREATE INDEX IF NOT EXISTS index_catalog_source_kind_generation_identityTitle ON catalog(source,kind,generation,identityTitle)")
                // Made again, so that it comes after the new one: see CatalogRow.
                db.execSQL("DROP INDEX IF EXISTS index_catalog_source_kind_generation")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_catalog_source_kind_generation ON catalog(source,kind,generation)")
                db.execSQL("DROP INDEX IF EXISTS index_catalog_kind_title")
            }
        }
        /** Columns that stay empty until a row is read again or AccountCatalog needs them. */
        val MIGRATION_21_22=object:Migration(21,22){
            override fun migrate(db:SupportSQLiteDatabase){
                db.execSQL("ALTER TABLE catalog ADD COLUMN streamKey TEXT")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_catalog_streamKey ON catalog(streamKey)")
                db.execSQL("ALTER TABLE active_catalog ADD COLUMN copies TEXT")
                db.execSQL("ALTER TABLE active_catalog ADD COLUMN revision INTEGER NOT NULL DEFAULT 0")
            }
        }
        @Volatile private var instance:CatalogDb?=null
        fun open(context:Context):CatalogDb=instance ?: synchronized(this) {
            instance ?: run { IdentityPublication.initialize(context); Room.databaseBuilder(context.applicationContext,CatalogDb::class.java,"streamcore-catalog.db").setJournalMode(RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING).addMigrations(MIGRATION_1_2,MIGRATION_2_3,MIGRATION_3_4,MIGRATION_4_5,MIGRATION_5_6,MIGRATION_6_7,MIGRATION_7_8,MIGRATION_8_9,MIGRATION_9_10,MIGRATION_10_11,MIGRATION_11_12,MIGRATION_12_13,MIGRATION_13_14,MIGRATION_14_15,MIGRATION_15_16,MIGRATION_16_17,MIGRATION_17_18,MIGRATION_18_19,MIGRATION_19_20,MIGRATION_20_21,MIGRATION_21_22).build().also{instance=it} }
        }
    }
}
