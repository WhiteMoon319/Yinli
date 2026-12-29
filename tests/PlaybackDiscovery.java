package io.github.whitemoon319.yinli;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** Scan supplied APKs as data on the JVM. No host code is executed. */
public final class PlaybackDiscovery {
    private static void check(boolean ok, String detail) {
        if (!ok) throw new AssertionError(detail);
    }

    private static void noDefaults(Targets t) {
        check(t.repeatSetMethod == null && t.repeatResetMethod == null && t.ringClass == null && t.ringCornerMethod == null && t.deskNavClass == null && t.bottomPlayClass == null
                && t.playEnvClass == null && t.playEnvMethod == null && t.playApiClass == null
                && t.serviceApiClass == null && t.serviceHolderClass == null && t.serviceHolderField == null
                && t.likeInteractorClass == null && t.likeInteractorMethod == null
                && t.modeActionClass == null && t.modeActionMethod == null && t.autoCloseClass == null
                && t.playSeekMethod == null && t.seekSourceClass == null && t.seekSourceField == null && t.seekValueField == null
                && t.queueDialogClass == null, "Missing or partial discovery must not select a playback target");
    }

    private static DexScan.MethodInfo member(int flags, String result, String... params) {
        return new DexScan.MethodInfo(null, "fixture", params, result, flags, 0, false);
    }

    private static void checkReaders() {
        DexScan.MethodInfo ok = member(1,"I");
        check("fixture".equals(TargetDiscovery.getter(List.of(ok,member(1,"I","I")),"fixture","I")), "No-arg reader");
        for (DexScan.MethodInfo bad : List.of(member(0,"I"),member(9,"I"),member(1,"I","J"),member(1,"F"))) {
            check(TargetDiscovery.getter(List.of(bad),"fixture","I") == null,"Incorrect reader accepted");
        }
        check(TargetDiscovery.getter(List.of(ok,member(1,"J")),"fixture","I") == null,"Ambiguous reader");
        DexScan.MethodInfo seek = new DexScan.MethodInfo(null,"seek",new String[]{"J","I"},"J",1,0,false);
        DexScan.MethodInfo fake = new DexScan.MethodInfo(null,"seek",new String[]{"J","I"},"V",1,0,false);
        check("seek".equals(TargetDiscovery.seekMethod(List.of(seek))) && TargetDiscovery.seekMethod(List.of(fake)) == null
                && TargetDiscovery.seekMethod(List.of(seek,fake)) == null,"Seek signature or ambiguity");
        Targets partial = new Targets();
        partial.playEnvClass="Env"; partial.playEnvMethod="obfuscated"; partial.playApiClass="Api";
        partial.serviceHolderClass="Owner"; partial.serviceHolderField="slot"; partial.serviceApiClass="Binder";
        partial.serviceTimeMethod="position"; partial.playSongMethod="now";
        noDefaults(Targets.merge(Targets.legacy(),partial));
        partial.playModeMethod="mode"; partial.queueListMethod="songs"; partial.repeatRemainingMethod="left";
        partial.playSeekMethod="seek"; partial.seekSourceClass="Source"; partial.seekSourceField="page";
        Targets usable = Targets.merge(Targets.legacy(),partial);
        check(usable.playSeekMethod == null && usable.seekSourceClass == null,"Missing source value");
        partial.seekValueField="code"; partial.scanIncomplete=true;
        check(Targets.merge(Targets.legacy(),partial).playSeekMethod == null,"Incomplete scan permitted seek");
        check("now".equals(usable.playSongMethod) && "mode".equals(usable.playModeMethod)
                && usable.queueListMethod == null && usable.queueFocusMethod == null
                && usable.repeatCountMethod == null && usable.repeatRemainingMethod == null,
                "Optional reader pairs must not leak into the core");
        System.out.println("PASS reader signature validation, ambiguity and independent capabilities");
    }

    private static void checkWriters() {
        String set = "setOneShotMultiRepeatCount", reset = "resetOneShotMultiRepeatCount";
        var setter = new DexScan.MethodInfo(null,set,new String[]{"I"},"Z",1,0,false);
        var clear = new DexScan.MethodInfo(null,reset,new String[0],"V",1,0,false);
        var methods = List.of(setter,clear);
        check(set.equals(TargetDiscovery.repeatWriter(methods,false))
                && reset.equals(TargetDiscovery.repeatWriter(methods,true)), "Repeat commands");
        for (var bad : List.of(new DexScan.MethodInfo(null,set,new String[]{"I"},"Z",9,0,false),
                new DexScan.MethodInfo(null,set,new String[]{"I"},"V",1,0,false),
                new DexScan.MethodInfo(null,set,new String[]{"J"},"Z",1,0,false), member(1,"Z","I")))
            check(TargetDiscovery.repeatWriter(List.of(bad),false) == null, "Accepted wrong repeat writer");
        check(TargetDiscovery.repeatWriter(List.of(setter,setter),false) == null
                && TargetDiscovery.repeatWriter(List.of(clear,clear),true) == null
                && TargetDiscovery.repeatWriter(List.of(new DexScan.MethodInfo(null,reset,new String[0],"I",1,0,false)),true) == null,
                "Duplicate setter or invalid reset");
        Targets group = new Targets();
        group.playEnvClass="Env"; group.playEnvMethod="open"; group.playApiClass="Api";
        group.playModeMethod="order"; group.playSongMethod="song";
        group.modeActionClass="Action"; group.modeActionMethod="toggle";
        group.repeatSetMethod="write"; group.repeatResetMethod="reset";
        check(Targets.merge(Targets.legacy(),group).repeatSetMethod == null,"Missing readers");
        group.repeatCountMethod="count"; group.repeatRemainingMethod="left"; group.scanIncomplete=true;
        Targets incomplete = Targets.merge(Targets.legacy(),group);
        check(incomplete.repeatSetMethod == null && incomplete.modeActionClass == null,"Incomplete writers");
        group.scanIncomplete=false; group.repeatResetMethod=null;
        check(Targets.merge(Targets.legacy(),group).repeatSetMethod == null,"Missing reset");
        System.out.println("PASS repeat setter and reset signatures, missing readers and incomplete scans");
    }

    private static void checkPartial() {
        noDefaults(Targets.legacy());
        Targets partial = new Targets();
        partial.ringClass = "Ring";
        partial.deskNavClass = "Nav";
        partial.playEnvMethod = "env";
        partial.likeInteractorClass = "Like";
        partial.modeActionClass = "Mode";
        partial.serviceApiClass = "Service";
        partial.autoCloseClass = "Timer";
        partial.queueDialogClass = "Dialog";
        noDefaults(Targets.merge(Targets.legacy(),partial));
        Targets incomplete = TargetDiscovery.scanApks(new File[]{null},null);
        check(incomplete.scanIncomplete, "Missing split marked cacheable");
        noDefaults(incomplete);
        System.out.println("PASS missing targets and incomplete member groups");
    }

    private static void roundTrip(Targets t, File cache) throws java.io.IOException {
        t.cacheKey = 123L;
        t.save(cache);
        Targets copy = Targets.load(cache);
        check(copy != null && copy.cacheKey == 123L && copy.isCoreDiscovered()
                && t.modeActionClass.equals(copy.modeActionClass) && t.modeActionMethod.equals(copy.modeActionMethod)
                && t.serviceHolderClass.equals(copy.serviceHolderClass) && t.serviceHolderField.equals(copy.serviceHolderField)
                && t.serviceApiClass.equals(copy.serviceApiClass) && t.playApiClass.equals(copy.playApiClass)
                && t.playEnvClass.equals(copy.playEnvClass) && t.playEnvMethod.equals(copy.playEnvMethod)
                && t.playSeekMethod.equals(copy.playSeekMethod)
                && t.seekSourceClass.equals(copy.seekSourceClass)
                && t.seekSourceField.equals(copy.seekSourceField)
                && t.seekValueField.equals(copy.seekValueField)
                && t.playSongMethod.equals(copy.playSongMethod)
                && t.playModeMethod.equals(copy.playModeMethod)
                && t.queueListMethod.equals(copy.queueListMethod)
                && t.queueFocusMethod.equals(copy.queueFocusMethod)
                && t.repeatCountMethod.equals(copy.repeatCountMethod)
                && t.repeatRemainingMethod.equals(copy.repeatRemainingMethod)
                && t.serviceTimeMethod.equals(copy.serviceTimeMethod)
                && t.serviceDurationMethod.equals(copy.serviceDurationMethod)
                && t.serviceSpeedMethod.equals(copy.serviceSpeedMethod)
                && t.likeInteractorClass.equals(copy.likeInteractorClass) && t.likeInteractorMethod.equals(copy.likeInteractorMethod),
                "Playback targets changed in the cache");
        check(copy.completeRing() && t.ringClass.equals(copy.ringClass) && t.ringCornerMethod.equals(copy.ringCornerMethod)
                && t.ringPaintField.equals(copy.ringPaintField) && t.ringWidthField.equals(copy.ringWidthField)
                && t.ringRadiusField.equals(copy.ringRadiusField), "Ring cache");
        check(copy.completeRepeatControl() && t.repeatSetMethod.equals(copy.repeatSetMethod)
                && t.repeatResetMethod.equals(copy.repeatResetMethod), "Repeat command cache");
        for(var part:Targets.Part.values()) for(String k:part.keys)
            check(java.util.Objects.equals(t.catalog(k),copy.catalog(k)),"Catalog cache "+k);
        Files.writeString(cache.toPath(),"catalog.MODERN=truncated\n",java.nio.file.StandardOpenOption.APPEND);
        check(Targets.load(cache)==null,"Truncated tab should invalidate cache");
        copy.repeatResetMethod = null;
        copy.save(cache);
        check(Targets.load(cache) == null,"Truncated command pair accepted");
        copy.repeatResetMethod = t.repeatResetMethod;
        copy.ringPaintField = null;
        copy.save(cache);
        check(Targets.load(cache) == null, "Truncated ring accepted");
        copy.ringPaintField = t.ringPaintField;
        copy.queueFocusMethod = null;
        copy.save(cache);
        check(Targets.load(cache) == null, "Truncated queue pair accepted");
        t.save(cache);
    }

    public static void main(String[] args) throws Exception {
        if (args.length == 0) throw new IllegalArgumentException("Supply at least one QQ Music base APK");
        checkPartial();
        checkReaders();
        checkWriters();
        Path dir = Files.createTempDirectory("yinli-discovery-");
        File cache = dir.resolve("targets.txt").toFile();
        try {
            for (String path : args) {
                File apk = new File(path);
                StringBuilder log = new StringBuilder();
                Targets found = TargetDiscovery.scanApks(new File[]{apk},log);
                check(found.completeRing() && found.deskNavClass != null && found.bottomPlayClass != null
                        && found.isCoreDiscovered() && found.playEnvClass != null && found.playEnvMethod != null && found.playApiClass != null
                        && found.serviceApiClass != null && found.serviceHolderClass != null && found.serviceHolderField != null
                        && found.likeInteractorClass != null && found.likeInteractorMethod != null
                        && found.modeActionClass != null && found.modeActionMethod != null
                        && found.queueDialogClass != null && found.autoCloseClass != null,
                        apk.getName()+" missing discovery results\n"+log);
                check(found.playSeekMethod != null && found.seekSourceClass != null && found.seekSourceField != null
                        && found.seekValueField != null, "Missing paused seek path\n"+log);
                check(found.completeRepeatControl(),"Unverified repeat owner or missing repeat control\n"+log);
                Targets merged = Targets.merge(Targets.legacy(),found);
                check(found.modeActionClass.equals(merged.modeActionClass) && found.modeActionMethod.equals(merged.modeActionMethod),
                        "Mode action lost in merge");
                check(merged.has(Targets.Part.SETTINGS) && merged.searchReady(true) && merged.searchReady(false)
                        && merged.has(Targets.Part.HEADER) && merged.has(Targets.Part.FAVORITE)
                        && merged.has(Targets.Part.SONG) && merged.has(Targets.Part.ID3),"Missing catalog targets\n"+log);
                check(merged.has(Targets.Part.FILE_CHECK) && merged.catalog("fileCheck")!=null,"Missing song file check\n"+log);
                if(merged.has(Targets.Part.STREAM)) check(merged.has(Targets.Part.STREAM_SUB) && merged.has(Targets.Part.STREAM_INNER)
                        && merged.queueReady(),"Partial local file adapter or queue");
                System.out.println("PASS "+apk.getName()+" settings="+merged.catalog("settingsOwner")+" load="+merged.catalog("modernLoad")+"/"+merged.catalog("classicLoad")+" fileCheck="+merged.catalog("fileCheck")+" stream="+merged.has(Targets.Part.STREAM)+" queue="+merged.queueReady());
                roundTrip(merged,cache);
                System.out.println("PASS "+apk.getName()+" cache, env="+found.playEnvClass+"#"+found.playEnvMethod+
                        " mode="+found.modeActionClass+"#"+found.modeActionMethod+" seek="+found.playSeekMethod
                        +" from="+found.seekSourceClass+"#"+found.seekSourceField+"."+found.seekValueField);
            }
            // Simulate a split with a conflicting action after the core is already complete.
            File a = new File(args[0]), b = new File(args[args.length-1]);
            StringBuilder log = new StringBuilder();
            Targets conflict = TargetDiscovery.scanApks(new File[]{a,b},log);
            check(!conflict.has(Targets.Part.SETTINGS) && !conflict.searchReady(true) && !conflict.searchReady(false)
                    && !conflict.has(Targets.Part.FAVORITE) && !conflict.has(Targets.Part.FILE_CHECK) && !conflict.queueReady(),"Ambiguous catalog targets survived");
            check(conflict.repeatSetMethod == null && conflict.repeatResetMethod == null,"Conflicting repeat action");
            check(conflict.modeActionClass == null && conflict.modeActionMethod == null
                    && log.indexOf("ambiguous play mode action") >= 0, "Ambiguous mode action was accepted\n"+log);
            check(conflict.playSeekMethod == null && conflict.seekSourceClass == null && log.indexOf("ambiguous seek source") >= 0,
                    "Conflicting seek source was accepted");
            check(conflict.ringClass == null && conflict.ringRadiusField == null && conflict.ringPaintField == null
                    && log.indexOf("ambiguous progress ring")>=0, "Ambiguous ring accepted");
            Targets missing = TargetDiscovery.scanApks(new File[]{a,dir.resolve("missing.apk").toFile()},null);
            for(var part:Targets.Part.values()) check(!missing.has(part),"Partial dex accepted for "+part);
            check(missing.repeatSetMethod == null && missing.repeatResetMethod == null,"Incomplete repeat action");
            check(missing.scanIncomplete && missing.ringClass == null && missing.ringCornerMethod == null,
                    "Incomplete ring discovery accepted");
            System.out.println("PASS progress ring field groups, conflicts and missing split");
            conflict.cacheKey = 124L;
            conflict.save(cache);
            Targets reloaded = Targets.load(cache);
            check(reloaded != null && reloaded.cacheKey == 124L && reloaded.modeActionClass == null
                    && reloaded.modeActionMethod == null, "Stale action survived cache replacement");
            System.out.println("PASS conflicting dex targets and stale cache replacement");
        } finally {
            Files.deleteIfExists(cache.toPath());
            Files.delete(dir);
        }
    }
}
