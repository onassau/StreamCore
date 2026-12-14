package nl.streamcore

fun main() {
    var count=0
    fun test(name:String, check:()->Unit) { check(); println("PASS $name"); count++ }
    val source=Source(name="Demo",url="https://example.test/playlist.m3u")
    test("Xtream URL decode and base path") { val x=xtream(source.copy(url="https://example.test:8443/path/get.php?username=a%2Bb&password=x%26y&type=m3u_plus"))!!; check(x.base=="https://example.test:8443/path"); check(x.user=="a+b"); check(x.password=="x&y"); check(x.api().contains("username=a%2Bb&password=x%26y")); check(x.stream("live","123","ts").endsWith("/live/a%2Bb/x%26y/123.ts")) }
    test("Plain M3U account unknown") { check(xtream(source)==null) }
    test("Direct mode never derives credentials") { check(xtream(source.copy(kind=SourceKind.DIRECT,user="a",password="b"))==null) }
    test("HTTP opt-in") { check(runCatching{validateUrl("http://example.test",false)}.isFailure); check(validateUrl("http://example.test",true).host=="example.test") }
    test("Reject unsupported schemes and embedded user info") { check(runCatching{validateUrl("file:///tmp/test",true)}.isFailure); check(runCatching{validateUrl("https://user:pass@example.test",false)}.isFailure) }
    test("Expiry timestamp, null and overflow") { check(expiryMillis("1813276800")==1813276800000L); check(expiryMillis("0")==null); check(expiryMillis("null")==null); check(expiryMillis(Long.MAX_VALUE.toString())==null) }
    test("M3U categories, quoted commas, relative URL and EPG") { val p=M3u.parse("""#EXTM3U x-tvg-url="guide.xml"
#EXTINF:-1 tvg-id="ch1" group-title="News, NL",Channel One
live/one.ts
#EXTINF:-1 group-title="Films",Movie A
movie/a.mp4
#EXTINF:-1 group-title="Series",Example S01E02
series/a.mp4
""",source); check(p.epgUrl=="https://example.test/guide.xml"); check(p.media.size==4); check(p.media.first().group=="News, NL"); check(p.media.first().url=="https://example.test/live/one.ts"); check(p.media.any{it.kind==MediaKind.MOVIE}); check(p.media.any{it.kind==MediaKind.SERIES && it.title=="Example"}); check(p.media.any{it.kind==MediaKind.EPISODE && it.season==1 && it.episode==2}) }
    test("HLS master is one playable item") { val p=M3u.parse("#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=2000\nvariant.m3u8",source); check(p.isHls); check(p.media.single().hls); check(p.media.single().url==source.url) }
    test("HLS media segments are not channels") { val p=M3u.parse("#EXTM3U\n#EXT-X-TARGETDURATION:6\n#EXTINF:6,\nsegment.ts\n#EXT-X-ENDLIST",source); check(p.isHls); check(p.media.size==1) }
    test("Unsafe playlist entries skipped") { val p=M3u.parse("#EXTM3U\n#EXTINF:-1,Unsafe\nhttp://example.test/a.ts\n#EXTINF:-1,Safe\nhttps://example.test/b.ts",source); check(p.media.single().title=="Safe") }
    test("Invalid non-playlist rejected") { check(runCatching{M3u.parse("<html>error</html>",source)}.isFailure) }
    test("Duplicate M3U items deduplicated") { val p=M3u.parse("#EXTM3U\n#EXTINF:-1,A\na.ts\n#EXTINF:-1,A\na.ts",source); check(p.media.size==1) }
    println("$count core checks passed")
}
