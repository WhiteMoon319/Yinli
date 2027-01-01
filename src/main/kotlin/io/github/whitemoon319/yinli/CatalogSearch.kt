package io.github.whitemoon319.yinli

import org.json.JSONArray
import org.json.JSONObject
import java.text.Normalizer
import java.util.Locale
import kotlin.math.abs

// Recording grouping adapted from Tingyu musicIdentity.ts, AGPL-3.0. See folia/NOTICE.txt.
/** Only metadata crosses between catalogues. Selection, favourites and playback retain their provider. */
internal data class CatalogSong(val id:String,val title:String,val artists:List<String>,val album:String,
                                val ms:Long,val aliases:List<String> = emptyList(),val ext:ExtCandidate? = null)
internal data class SearchSlot(val alternative:CatalogSong?,val following:List<CatalogSong>)
internal object CatalogSearch {
    const val OPT="neteaseInSearch"
    const val LIMIT=12
    private val whitespace=Regex("\\s+")
    private val versions=Regex("""\b(?:live|remaster(?:ed)?|remix|instrumental|acoustic|cover|demo|edit|version|karaoke|mix)\b|伴奏|翻唱|重制|重录|现场|不插电|纯音乐|加速|降调|升调|粤语|国语|日语|英文版""")
    private val missing=setOf("","群星","未知","未知专辑","未知歌手","unknown","unknown album","unknown artist","various artists")
    private fun norm(s:String)=Normalizer.normalize(s,Normalizer.Form.NFKC).trim().lowercase(Locale.ROOT).replace(whitespace," ")
    private data class Identity(val name:String,val artists:List<String>,val album:String,val tags:Set<String>)
    private fun identity(song:CatalogSong):Identity? {
        val t=norm(song.title);val a=norm(song.album);val names=song.artists.map(::norm).sorted()
        if(t in missing || a in missing || names.isEmpty() || names.any { it in missing } || song.ms<=0) return null
        val tags=versions.findAll(norm((listOf(t,a)+song.aliases).joinToString(" "))).map { it.value }.toSet()
        return Identity(t,names,a,tags)
    }
    fun plan(original:List<CatalogSong>,external:List<CatalogSong>):Map<String,SearchSlot> {
        val qq=original.distinctBy { it.id }.take(600)
        val cloud=external.distinctBy { it.id }.take(120)
        if(qq.isEmpty() || cloud.isEmpty()) return emptyMap()
        val buckets=qq.groupBy(::identity)
        val candidates=cloud.associateWith { song ->
            identity(song)?.let { buckets[it] }?.filter { abs(it.ms-song.ms)<=1000L }.orEmpty()
        }
        val counts=candidates.values.flatten().groupingBy { it.id }.eachCount()
        val matched=mutableMapOf<String,CatalogSong>()
        val unique=mutableListOf<CatalogSong>()
        for((item,hits) in candidates) {
            val hit=hits.singleOrNull()
            if(hit!=null && counts[hit.id]==1) matched[hit.id]=item else unique+=item
        }
        // A supplemental row belongs to one existing QQ row. Appending pages never reorders QQ's list.
        val following=linkedMapOf<String,MutableList<CatalogSong>>()
        for((i,item) in unique.withIndex()) {
            val anchor=qq[minOf(i*2,qq.lastIndex)]
            following.getOrPut(anchor.id){mutableListOf()}.add(item)
        }
        return (matched.keys+following.keys).associateWith { SearchSlot(matched[it],following[it].orEmpty()) }
    }
    private fun strings(array:JSONArray?,objects:Boolean):List<String> = buildList {
        if(array!=null) for(i in 0 until minOf(24,array.length())) {
            val name=if(objects) array.optJSONObject(i)?.optString("name").orEmpty() else array.optString(i)
            if(name.isNotBlank() && name!="null") add(name.trim().take(120))
        }
    }
    fun parse(data:String):List<CatalogSong> {
        val result=JSONObject(data)
        require(result.optInt("code")==200)
        val songs=result.getJSONObject("result").optJSONArray("songs") ?: return emptyList()
        return buildList {
            for(i in 0 until minOf(LIMIT,songs.length())) {
                val raw=songs.optJSONObject(i) ?: continue
                val id=raw.optLong("id");val name=raw.optString("name").trim()
                if(id<=0 || name.isEmpty() || name=="null") continue
                val artists=strings(raw.optJSONArray("artists") ?: raw.optJSONArray("ar"),true)
                val album=(raw.optJSONObject("album") ?: raw.optJSONObject("al"))?.optString("name").orEmpty()
                val aliases=strings(raw.optJSONArray("alias") ?: raw.optJSONArray("alia"),false)
                add(CatalogSong(id.toString(),name.take(240),artists,album.take(160),raw.optLong("duration",raw.optLong("dt")),aliases))
            }
        }
    }
    /** Fetch canonical metadata by ID before offering a transfer. Never search by title. */
    fun lookup(entry: CloudTransfer): CatalogSong? {
        val body = JSONObject(String(web("https://music.163.com/api/song/detail?ids=%5B${entry.id}%5D", 700000), Charsets.UTF_8))
        if (body.optInt("code") != 200) return null
        val row = body.optJSONArray("songs")?.optJSONObject(0) ?: return null
        val title = row.optString("name").trim()
        val artists = strings(row.optJSONArray("artists") ?: row.optJSONArray("ar"), true)
        val album = (row.optJSONObject("album") ?: row.optJSONObject("al"))?.optString("name").orEmpty()
        val ms = row.optLong("duration", row.optLong("dt"))
        if (!entry.matches(row.optLong("id"), ms) || title.isBlank() || artists.isEmpty()) return null
        return CatalogSong(entry.id.toString(), title.take(240), artists, album.take(160), ms)
    }
    fun fetch(query:String,page:Int):List<CatalogSong> {
        require(query.isNotBlank() && query.length<=150 && page in 0..9)
        return parse(String(web("https://music.163.com/api/v1/search/get?s=${encoded(query)}&type=1&limit=$LIMIT&offset=${page*LIMIT}",700000),Charsets.UTF_8))
    }
}

/** QQ 21.0.7.8 search payload. This is a local display object, never a QQ song identifier. */
/** Resolve the whole tab before installing hooks. Keep only metadata, never a host instance. */
internal class SearchAccess(t:Targets,loader:ClassLoader,modern:Boolean,fragment:Class<*>,view:Class<*>,row:Class<*>) {
    private val key=if(modern) "modern" else "classic"
    private val controller=loader.loadClass(t.catalog(key+"Controller"))
    private val instance=controller.getMethod(t.catalog(key+"Instance"))
    private val term=controller.getMethod(t.catalog(key+"Query"))
    private val getter=if(modern) fragment.getMethod(t.catalog("modernList")) else null
    private val field=if(modern) null else loader.loadClass(t.catalog("listBase")).getDeclaredField(t.catalog("listField")).apply { isAccessible=true }
    val model=SearchModel(row)
    init {
        require(t.searchReady(modern) && instance.returnType==controller && java.lang.reflect.Modifier.isStatic(instance.modifiers))
        require(term.returnType==String::class.java && !java.lang.reflect.Modifier.isStatic(term.modifiers))
        require(if(getter!=null) android.view.ViewGroup::class.java.isAssignableFrom(getter.returnType)
            else field!!.declaringClass.isAssignableFrom(fragment) && field.type==android.widget.ListView::class.java)
        require(view.getDeclaredField(t.catalog(key+"Data")).type==row)
        val holder=view.getMethod("getViewHolder").returnType
        for(name in listOf("rowTitle","rowDetail")) require(holder.getMethod(t.catalog(name)).returnType==android.widget.TextView::class.java)
    }
    fun query()=(term.invoke(instance.invoke(null)) as? String).orEmpty().trim()
    fun list(owner:Any)=(if(getter!=null) getter.invoke(owner) else field!!.get(owner)) as? android.view.ViewGroup
}

internal class SearchModel(private val row:Class<*>) {
    // Both model classes follow the row's declared types. Gson's wire name survives obfuscation.
    private fun nameField(type:Class<*>)=type.fields.single { field ->
        field.type==String::class.java && !java.lang.reflect.Modifier.isStatic(field.modifiers) &&
            (field.name=="name" || field.declaredAnnotations.any { a ->
                val annotation=a.annotationClass.java
                annotation.name.endsWith(".SerializedName") && annotation.getMethod("value").invoke(a)=="name"
            })
    }
    private val id=row.getField("id")
    private val mid=row.getField("mid")
    private val name=row.getField("name")
    private val title=row.getField("title")
    private val seconds=row.getField("interval")
    private val record=row.getField("album")
    private val artists=row.getField("singerList")
    private val singer=(artists.genericType as java.lang.reflect.ParameterizedType).actualTypeArguments.single() as Class<*>
    private val album=record.type
    private val artistName=nameField(singer)
    private val albumName=nameField(album)
    private val fake=row.getMethod("isFakeSearchSong")
    fun key(item:Any):String? {
        if(!row.isInstance(item)) return null
        val n=id.getLong(item)
        if(n>0) return "qq:$n"
        return (mid.get(item) as? String)?.takeIf { it.isNotBlank() }?.let { "mid:$it" }
    }
    fun read(item:Any):CatalogSong? {
        val key=key(item) ?: return null
        if(fake.invoke(item)==true) return null
        val label=(name.get(item) as? String).orEmpty().ifBlank { (title.get(item) as? String).orEmpty() }
        if(label.isBlank()) return null
        val people=(artists.get(item) as? List<*>)?.filterNotNull()?.map { (artistName.get(it) as? String).orEmpty() }.orEmpty()
        return CatalogSong(key,label,people,record.get(item)?.let { albumName.get(it) as? String }.orEmpty(),seconds.getInt(item)*1000L)
    }
    fun local(item:CatalogSong):Any {
        val value=row.getConstructor().newInstance()
        name.set(value,item.title);title.set(value,item.title)
        seconds.setInt(value,(item.ms.coerceIn(0,86400000)/1000).toInt())
        record.set(value,album.getConstructor().newInstance().also { albumName.set(it,item.album) })
        artists.set(value,item.artists.map { label -> singer.getConstructor().newInstance().also { artistName.set(it,label) } })
        id.setLong(value,0L);mid.set(value,"")
        return value
    }
    fun labels(value:Any):Pair<String,String> {
        val names=(artists.get(value) as List<*>).joinToString(" / ") { artistName.get(it) as String }
        val detail=listOf(names,albumName.get(record.get(value)) as String).filter { it.isNotBlank() }.joinToString(" - ")
        return (title.get(value) as String) to detail
    }
}
