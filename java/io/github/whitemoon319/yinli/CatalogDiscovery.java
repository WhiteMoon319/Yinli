package io.github.whitemoon319.yinli;

import java.util.*;
import static io.github.whitemoon319.yinli.DexScan.*;
import static io.github.whitemoon319.yinli.Targets.Part.*;
import io.github.whitemoon319.yinli.Targets.Part;

/** Shares the core scan. Only strings, never a dex buffer or host object, survive a visit. */
final class CatalogDiscovery {
    private static final String QQ="Lcom/tencent/qqmusic/", SEARCH=QQ+"fragment/search/";
    private static final String GSON=QQ+"business/online/response/gson/", ITEM=GSON+"SearchResultItemSongGson;";
    private static final String RESP=GSON+"SearchResultRespGson;", SONG_DESC=TargetDiscovery.SONGINFO_DESC;
    private static final String STRING="Ljava/lang/String;", COPY="Ljava/util/concurrent/CopyOnWriteArrayList;";
    private static final String MP=QQ+"mediaplayer/upstream/", FACTORY=MP+"IDataSourceFactory;";
    private static final String ID3_DESC="Lcom/tencent/qqmusicplayerprocess/songinfo/definition/ID3;";
    private final EnumMap<Part,String[]> groups=new EnumMap<>(Part.class);
    private final EnumSet<Part> ambiguous=EnumSet.noneOf(Part.class);
    private final Set<String> extFileCandidates=new LinkedHashSet<>();
    private final Map<String,Set<String>> extStreamCandidates=new LinkedHashMap<>();
    private final Map<String,Integer> extArgCreateCounts=new HashMap<>();
    boolean failed;
    void offer(Part part,String... values) {
        if (groups.containsKey(part)) ambiguous.add(part);
        else groups.put(part,values);
    }
    private static boolean sig(MethodInfo m,String ret,String... args) {
        return !m.isStatic() && ret.equals(m.ret) && Arrays.equals(m.params,args);
    }
    private static boolean named(ClassInfo c,String name,String ret,String... args) {
        for(MethodInfo m:c.methods()) if(m.name.equals(name) && m.isPublic() && sig(m,ret,args)) return true;
        return false;
    }
    private static String unique(Collection<String> names) { return names.size()==1?names.iterator().next():null; }
    private static boolean hasText(List<Event> events,String value) {
        for(Event e:events) if(value.equals(e.str)) return true;
        return false;
    }
    void visit(DexScan dex) {
        boolean settings=dex.containsString("KEY_PERMISSION_CHECK") && dex.containsString("KEY_PLAY_SPEED_UP_SERVICE_ENABLED");
        boolean search=dex.containsString(RESP) && dex.containsString("itemSong");
        boolean row=dex.containsString("getResultInfoGson") && dex.containsString(ITEM);
        boolean labels=dex.containsString("getViewHolder") && dex.containsString(SEARCH+"view/SearchSongArrayView;");
        boolean header=dex.containsString("[addHeaderView]init mHeaderInitHeight = %s");
        boolean likes=dex.containsString("addToILike") && dex.containsString("deleteFromILike");
        boolean queue=dex.containsString("switchPos") && dex.containsString("addNextPlaySong");
        boolean stream=dex.containsString(FACTORY);
        for(ClassInfo c:dex.classes()) {
            String d=c.desc;
            if(!d.startsWith("Lcom/tencent/qqmusic")) continue;
            if(settings && d.startsWith(QQ+"fragment/morefeatures/settings/") && !c.isAbstract()) settings(c);
            if(search && d.startsWith(SEARCH) && !c.isAbstract() && d.indexOf('$')<0) fragment(c);
            if(d.equals(QQ+"fragment/SearchBaseListFragment;")) {
                for(FieldInfo f:c.fields()) if(!f.isStatic && "Landroid/widget/ListView;".equals(f.type)) offer(LIST,c.dotted(),f.name);
            }
            if(row && d.startsWith(SEARCH+"view/") && !c.isAbstract()) row(c);
            if(labels && d.equals(SEARCH+"view/SearchSongArrayView;")) labels(c);
            if(header && d.endsWith("/RefreshableRecyclerViewNew;")) header(c);
            if(likes && d.startsWith(QQ+"business/userdata/") && !c.isAbstract()) favorite(c);
            if(queue && c.isInterface() && d.startsWith(QQ+"common/ipc/")) queue(c);
            if(stream && (d.startsWith(MP) || d.startsWith("Lcom/tencent/qqmusicplayerprocess/audio/playermanager/"))) factory(c);
            if(d.startsWith(MP)) extTypes(c);
            if(d.equals(SONG_DESC)) song(c);
            if(d.equals(ID3_DESC)) id3(c);
            if(d.endsWith("/songinfo/module/extension/BasicSongPro;")) duration(c);
            if(d.endsWith("/audio/playlist/MusicPlayList;")) playlist(c);
        }
    }
    private void settings(ClassInfo c) {
        if(!named(c,"createSettingProvider",COPY) || !named(c,"onEvent","V","I")) return;
        Set<String> contexts=new HashSet<>(), lists=new HashSet<>();
        for(MethodInfo m:c.methods()) {
            if(m.name.equals("createSettingProvider") && sig(m,COPY)) {
                List<Event> events=c.dex.events(m);
                if(!hasText(events,"KEY_PERMISSION_CHECK") || !hasText(events,"KEY_PLAY_SPEED_UP_SERVICE_ENABLED")) return;
                for(Event e:events) if(e.field!=null && e.field.cls.equals(c.superDesc) && e.field.type.equals("Landroid/content/Context;")) contexts.add(e.field.name);
            } else if(m.name.equals("onEvent") && sig(m,"V","I")) {
                for(Event e:c.dex.events(m)) if(e.field!=null && e.field.cls.equals(c.superDesc) && e.field.type.equals("Ljava/util/List;")) lists.add(e.field.name);
            }
        }
        if(contexts.size()==1 && lists.size()==1) offer(SETTINGS,c.dotted(),dot(c.superDesc),unique(contexts),unique(lists));
    }
    private void fragment(ClassInfo c) {
        if(!named(c,"onDestroy","V")) return;
        List<String> loads=new ArrayList<>(), resets=new ArrayList<>();
        Set<String> getters=new HashSet<>();
        String owner=null,instance=null,query=null;boolean modern=false;
        for(MethodInfo m:c.methods()) {
            if(m.isStatic()) continue;
            boolean load=Arrays.equals(m.params,new String[]{RESP,"I"});
            boolean init=m.name.equals("initData") && sig(m,"V","Landroid/os/Bundle;");
            boolean reset=sig(m,"V");
            if(!load && !init && !reset) continue;
            List<Event> events=c.dex.events(m);
            boolean parent=false,clear=false,body=false,items=false;
            for(int i=0;i<events.size();i++) {
                Event e=events.get(i);
                if(load && e.field!=null) {
                    body|=e.field.cls.equals(RESP) && e.field.name.equals("body");
                    items|=e.field.name.equals("itemSong") && e.field.type.equals("Ljava/util/List;");
                }
                MethodRef r=e.method;
                if(r==null) continue;
                if(r.params.length==0 && r.ret.endsWith("/RefreshableRecyclerViewNew;") && r.cls.endsWith("/SearchBaseListFragmentNew;")) getters.add(r.name);
                if(reset && !m.name.equals("onDestroy")) {
                    parent|=(e.op==0x6f || e.op==0x75) && r.name.equals(m.name) && r.params.length==0;
                    clear|=r.name.equals("clear") && (r.cls.equals("Ljava/util/List;") || r.cls.equals("Ljava/util/ArrayList;"));
                }
                // Both layouts store the active term in Bundle.putString("key", controller.query()).
                if(init && r.params.length==0 && r.ret.equals(r.cls) && r.cls.startsWith(SEARCH) && i+3<events.size()) {
                    MethodRef q=events.get(i+1).method,put=events.get(i+3).method;
                    if(q!=null && r.cls.equals(q.cls) && q.params.length==0 && STRING.equals(q.ret)
                            && "key".equals(events.get(i+2).str) && put!=null && put.name.equals("putString")) {
                        if(owner!=null) return;
                        owner=dot(r.cls);instance=r.name;query=q.name;
                    }
                }
            }
            if(load && body && items) { loads.add(m.name);modern=m.ret.equals("V"); }
            if(parent && clear) resets.add(m.name);
        }
        if(loads.size()!=1 || resets.size()!=1 || owner==null) return;
        if(modern && getters.size()==1) offer(MODERN,c.dotted(),unique(loads),unique(resets),unique(getters),owner,instance,query);
        if(!modern && getters.isEmpty()) offer(CLASSIC,c.dotted(),unique(loads),unique(resets),owner,instance,query);
    }
    private void row(ClassInfo c) {
        boolean modern=named(c,"setData","V",ITEM,"I"), classic=named(c,"setData","V",ITEM,SONG_DESC,"I");
        if(modern==classic) return;
        for(MethodInfo m:c.methods()) if(m.name.equals("getResultInfoGson") && sig(m,ITEM)) {
            for(Event e:c.dex.events(m)) if(e.op==0x54 && c.desc.equals(e.field.cls) && ITEM.equals(e.field.type))
                offer(modern?ROW_NEW:ROW_OLD,c.dotted(),e.field.name);
        }
    }
    private void labels(ClassInfo c) {
        for(MethodInfo getter:c.methods()) if(getter.name.equals("getViewHolder") && getter.params.length==0) {
            Map<List<String>,Integer> pairs=new HashMap<>();
            for(MethodInfo m:c.methods()) if(sig(m,"V",getter.ret,"Z")) {
                List<String> pair=new ArrayList<>();
                for(Event e:c.dex.events(m)) if(e.method!=null && getter.ret.equals(e.method.cls) && e.method.params.length==0
                        && "Landroid/widget/TextView;".equals(e.method.ret)) {
                    pair.add(e.method.name);if(pair.size()==2) break;
                }
                if(pair.size()==2 && !pair.get(0).equals(pair.get(1))) pairs.merge(pair,1,Integer::sum);
            }
            for(Map.Entry<List<String>,Integer> entry:pairs.entrySet()) if(entry.getValue()>=2)
                offer(LABELS,entry.getKey().get(0),entry.getKey().get(1));
        }
    }
    private void header(ClassInfo c) {
        for(MethodInfo m:c.methods()) if(m.isPublic() && sig(m,"V","Landroid/view/View;")) {
            List<Event> events=c.dex.events(m);
            if(!hasText(events,"[addHeaderView]init mHeaderInitHeight = %s")) continue;
            Set<String> fields=new HashSet<>();
            for(Event e:events) if(e.op==0x54 && c.desc.equals(e.field.cls) && e.field.type.equals("Landroid/widget/LinearLayout;")) fields.add(e.field.name);
            if(fields.size()==1) offer(HEADER,c.dotted(),unique(fields),m.name);
        }
    }
    private void favorite(ClassInfo c) {
        if(!named(c,"isILike","Z",SONG_DESC) || !named(c,"addToILike","I",SONG_DESC) || !named(c,"deleteFromILike","Z",SONG_DESC)) return;
        for(MethodInfo m:c.methods()) if(m.isPublic() && m.isStatic() && m.params.length==0 && c.desc.equals(m.ret))
            offer(FAVORITE,c.dotted(),m.name);
    }
    private void queue(ClassInfo c) {
        if(!named(c,"getPlaySong",SONG_DESC) || !named(c,"getNormalSongByPos",SONG_DESC,"I")
                || !named(c,"switchPos","I","I","I","J") || !named(c,"resumeMusic","I","I")) return;
        for(MethodInfo m:c.methods()) if(m.name.equals("addNextPlaySong") && m.isPublic() && m.params.length==2
                && m.params[0].equals(SONG_DESC) && m.ret.equals("I") && m.params[1].endsWith("/ExtraInfo;"))
            offer(QUEUE,c.dotted(),dot(m.params[1]));
    }
    private final Map<String,List<String>> children=new HashMap<>();
    private final Map<String,List<String[]>> wrappers=new HashMap<>();
    private String fileSource;
    // The obfuscated upstream data-source names may change between QQ builds.
    // Candidate file/stream sources are selected only by IDataSource, public
    // constructor shape and the InputStream factory method's return type.
    private static final String IDS=MP+"IDataSource;";
    private static final String INPUT_STREAM="Ljava/io/InputStream;";
    private void extTypes(ClassInfo c) {
        if(c.isInterface()) {
            int creates=0;
            for(MethodInfo m:c.methods()) {
                if(m.isPublic() && !m.isStatic() && m.params.length==0 && INPUT_STREAM.equals(m.ret)) creates++;
            }
            if(creates>0) extArgCreateCounts.put(c.desc,creates);
            return;
        }
        if(c.isAbstract() || !Arrays.asList(c.ifaces).contains(IDS)) return;
        String dotted=c.dotted();
        for(MethodInfo m:c.methods()) {
            if(!m.name.equals("<init>") || !m.isPublic() || m.params.length!=1) continue;
            String arg=m.params[0];
            if(STRING.equals(arg)) extFileCandidates.add(dotted);
            else if(arg!=null && arg.startsWith("L") && arg.endsWith(";"))
                extStreamCandidates.computeIfAbsent(dotted,k->new LinkedHashSet<>()).add(arg);
        }
    }
    private void factory(ClassInfo c) {
        if(c.superDesc!=null && c.superDesc.startsWith(MP) && c.desc.startsWith(MP)
                && named(c,"createNativeDataSource",MP+"INativeDataSource;") && !named(c,"createDataSource",MP+"IDataSource;"))
            children.computeIfAbsent(c.superDesc,k->new ArrayList<>()).add(c.dotted());
        if(!Arrays.asList(c.ifaces).contains(FACTORY)) return;
        boolean local=false;
        for(MethodInfo m:c.methods()) if(m.name.equals("createNativeDataSource")) {
            for(Event e:c.dex.events(m)) if(e.method!=null && e.method.cls.equals(MP+"NativeDataSourceFactory;") && e.method.name.equals("localFile")) local=true;
        }
        for(MethodInfo m:c.methods()) if(m.name.equals("createDataSource") && sig(m,MP+"IDataSource;")) {
            List<Event> events=c.dex.events(m);
            for(int i=1;i<events.size();i++) {
                Event prev=events.get(i-1);MethodRef call=events.get(i).method;
                if(prev.op!=0x54 || !prev.field.cls.equals(c.desc) || !prev.field.type.equals(STRING) || call==null
                        || !call.name.equals("<init>") || !call.cls.startsWith(MP) || !Arrays.equals(call.params,new String[]{STRING})) continue;
                if(local && c.desc.startsWith(MP)) {
                    offer(STREAM,c.dotted(),prev.field.name);fileSource=call.cls;
                } else if(c.desc.contains("/audio/playermanager/")) {
                    wrappers.computeIfAbsent(call.cls,k->new ArrayList<>()).add(new String[]{c.dotted(),prev.field.name});
                }
            }
        }
    }
    private static String reader(ClassInfo c,String field,String type) {
        List<String> names=new ArrayList<>();
        for(MethodInfo m:c.methods()) if(m.isPublic() && sig(m,type)) {
            List<Event> events=c.dex.events(m);
            if(events.size()==1 && events.get(0).field!=null && events.get(0).field.name.equals(field)
                    && events.get(0).field.cls.equals(c.desc) && events.get(0).field.type.equals(type)) names.add(m.name);
        }
        return unique(names);
    }
    private void playlist(ClassInfo c) {
        for(MethodInfo m:c.methods()) if(m.isPublic() && sig(m,COPY)) {
            List<String> flags=new ArrayList<>();int lists=0;
            for(Event e:c.dex.events(m)) if(e.field!=null && c.desc.equals(e.field.cls)) {
                if(e.op==0x55) flags.add(e.field.name);
                if(e.op==0x54 && COPY.equals(e.field.type)) lists++;
            }
            // The two guards select special queues before the ordinary backing list.
            if(flags.size()==2 && lists==3 && !flags.get(0).equals(flags.get(1)))
                offer(LIST_ORDER,c.dotted(),m.name,reader(c,flags.get(0),"Z"),reader(c,flags.get(1),"Z"));
        }
    }
    private void id3(ClassInfo c) {
        for(MethodInfo m:c.methods()) if(m.name.equals("toString") && sig(m,STRING)) {
            List<Event> events=c.dex.events(m);
            if(!hasText(events,"[title=%s, album=%s, artist=%s]")) continue;
            List<String> names=new ArrayList<>();
            for(Event e:events) if(e.op==0x54 && c.desc.equals(e.field.cls) && STRING.equals(e.field.type)) names.add(e.field.name);
            if(names.size()!=3 || new HashSet<>(names).size()!=3) continue;
            List<String> setters=new ArrayList<>();
            for(String field:names) {
                List<String> candidates=new ArrayList<>();
                for(MethodInfo setter:c.methods()) if(setter.isPublic() && sig(setter,"V",STRING))
                    for(Event e:c.dex.events(setter)) if(e.op==0x5b && c.desc.equals(e.field.cls) && field.equals(e.field.name)) candidates.add(setter.name);
                setters.add(unique(candidates));
            }
            id3Title=setters.get(0);offer(ID3,setters.get(1),setters.get(2));
        }
    }
    // Link the known duration getter to its setter via the same long field, even across dex files.
    private final Map<String,String> songReads=new HashMap<>(), proReads=new HashMap<>();
    private final Map<String,List<String>> songWrites=new HashMap<>(), proWrites=new HashMap<>(), titles=new HashMap<>();
    private String id3Title;
    private void duration(ClassInfo c) {
        for(MethodInfo m:c.methods()) if(sig(m,"J") || sig(m,c.desc,"J")) {
            List<Event> events=c.dex.events(m);
            if(events.size()!=1 || events.get(0).field==null) continue;
            Event e=events.get(0);String key=e.field.cls+e.field.name;
            if(e.op==0x53 && sig(m,"J")) proReads.put(m.name,key);
            if(e.op==0x5a && sig(m,c.desc,"J")) proWrites.computeIfAbsent(key,k->new ArrayList<>()).add(m.name);
        }
    }
    private final List<String> keys=new ArrayList<>(),locals=new ArrayList<>(),paths=new ArrayList<>(),id3s=new ArrayList<>(),checks=new ArrayList<>();
    private void song(ClassInfo c) {
        for(MethodInfo m:c.methods()) {
            if(m.name.equals("<init>") && m.params.length==3 && m.params[0].equals("J") && m.params[1].equals("I") && m.params[2].endsWith("/BasicSongPro;")) {
                List<Event> events=c.dex.events(m);
                for(int i=1;i<events.size();i++) {
                    Event e=events.get(i);MethodRef call=events.get(i-1).method;
                    if(e.op==0x5a && e.field.cls.equals(c.desc) && call!=null && c.desc.equals(call.cls)
                            && call.ret.equals("J") && Arrays.equals(call.params,new String[]{"J","J"})) keys.add(reader(c,e.field.name,"J"));
                }
            }
            if(!m.isPublic()) continue;
            if(sig(m,"Z") && m.codeOff>0) {
                int selfZ=0; boolean staticCheck=false;
                for(Event e:c.dex.events(m)) {
                    MethodRef r=e.method;
                    if(r==null) continue;
                    if(r.cls.equals(c.desc) && r.ret.equals("Z") && r.params.length==0) selfZ++;
                    else if(r.ret.equals("Z") && r.params.length==1 && r.params[0].equals(c.desc)) staticCheck=true;
                }
                if(selfZ>=2 && staticCheck) checks.add(m.name);
            }
            if(sig(m,ID3_DESC)) id3s.add(m.name);
            if(sig(m,"Z") && m.codeOff>0 && c.dex.u4(m.codeOff+12)==8) {
                // iget int, if-nez, true, goto, false, return. Reject other type predicates.
                int b=m.codeOff+16;
                if((c.dex.u2(b)&255)==0x52 && c.dex.u2(b+4)==0x38+1 && c.dex.u2(b+6)==4
                        && c.dex.u2(b+8)==0x1012 && c.dex.u2(b+10)==0x228 && c.dex.u2(b+12)==0x12 && c.dex.u2(b+14)==0xf) locals.add(m.name);
            }
            if(sig(m,"V",STRING)) {
                for(Event e:c.dex.events(m)) {
                    if(e.str!=null && e.str.startsWith("[setFilePath]")) paths.add(m.name);
                    if(e.method!=null && e.method.cls.equals(ID3_DESC) && Arrays.equals(e.method.params,new String[]{STRING}))
                        titles.computeIfAbsent(e.method.name,k->new ArrayList<>()).add(m.name);
                }
            }
            if(sig(m,"J") || sig(m,"V","J")) for(Event e:c.dex.events(m)) {
                MethodRef r=e.method;
                if(r==null || !r.cls.endsWith("/BasicSongPro;")) continue;
                if(sig(m,"J") && r.ret.equals("J") && r.params.length==0) songReads.put(m.name,r.name);
                if(sig(m,"V","J") && r.ret.equals(r.cls) && Arrays.equals(r.params,new String[]{"J"}))
                    songWrites.computeIfAbsent(r.name,k->new ArrayList<>()).add(m.name);
            }
        }
    }
    private static String one(Map<String,List<String>> map,String key) { return unique(map.getOrDefault(key,Collections.emptyList())); }
    void finish(Targets t,StringBuilder log) {
        if(failed) return;
        String writer=one(proWrites,proReads.get(songReads.get(t.songDurMethod)));
        if(groups.containsKey(ID3) && !ambiguous.contains(ID3)) offer(SONG,unique(keys),unique(locals),unique(paths),unique(id3s),one(titles,id3Title),one(songWrites,writer));
        if(groups.containsKey(SONG)) { String check=unique(checks); if(check!=null) offer(FILE_CHECK,check); }
        if(groups.containsKey(STREAM) && !ambiguous.contains(STREAM)) {
            offer(STREAM_SUB,one(children,"L"+groups.get(STREAM)[0].replace('.','/')+";"));
            List<String[]> inner=wrappers.get(fileSource);
            if(inner!=null && inner.size()==2) offer(STREAM_INNER,inner.get(0)[0],inner.get(0)[1],inner.get(1)[0],inner.get(1)[1]);
        }
        if(extFileCandidates.size()==1) offer(EXT_FILE,extFileCandidates.iterator().next());
        else if(extFileCandidates.size()>1) ambiguous.add(EXT_FILE);
        List<String[]> extStreams=new ArrayList<>();
        for(Map.Entry<String,Set<String>> entry:extStreamCandidates.entrySet()) {
            for(String arg:entry.getValue()) {
                if(extArgCreateCounts.getOrDefault(arg,0)==1) extStreams.add(new String[]{entry.getKey(),dot(arg)});
            }
        }
        if(extStreams.size()==1) offer(EXT_STREAM,extStreams.get(0)[0],extStreams.get(0)[1]);
        else if(extStreams.size()>1) ambiguous.add(EXT_STREAM);
        if(groups.containsKey(MODERN) && groups.containsKey(CLASSIC)) {
            String[] a=groups.get(MODERN),b=groups.get(CLASSIC);
            for(int i=0;i<3;i++) if(!a[i+4].equals(b[i+3])) { ambiguous.add(MODERN);ambiguous.add(CLASSIC); }
        }
        log.append("catalog:");
        for(Part part:Part.values()) if(!ambiguous.contains(part) && groups.containsKey(part) && t.putGroup(part,groups.get(part))) log.append(' ').append(part.name());
        log.append(" ambiguous=").append(ambiguous).append('\n');
    }
}
