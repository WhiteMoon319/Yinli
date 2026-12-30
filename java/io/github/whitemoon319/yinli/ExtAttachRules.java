package io.github.whitemoon319.yinli;

/**
 * Pure sequencing for attaching an override/fallback data source.
 *
 * The host method must be invoked exactly once. The override is acknowledged
 * only after that invocation returns normally. If the host rejects the new
 * factory by throwing, the exception propagates and no fallback call is made;
 * the pending activation then times out without an ack and rolls back.
 */
final class ExtAttachRules {

    interface HostCall {
        Object proceed(boolean hasReplacement, Object replacement) throws Throwable;
    }

    interface Ack {
        void applied(ExtOverride.Binding binding);
    }

    static final class Selection {
        final Object replacement;
        final ExtOverride.Binding binding;

        private Selection(Object replacement, ExtOverride.Binding binding) {
            this.replacement = replacement;
            this.binding = binding;
        }

        boolean isOverride() { return binding != null; }
    }

    private ExtAttachRules() {}

    static Selection original() {
        return new Selection(null, null);
    }

    static Selection override(Object factory, ExtOverride.Binding binding) {
        if (factory == null || binding == null) throw new IllegalArgumentException("override");
        return new Selection(factory, binding);
    }

    static Selection catalog(Object factory) {
        if (factory == null) throw new IllegalArgumentException("catalog");
        return new Selection(factory, null);
    }

    /** Network preflight can outlive a track, the switch, or its pending token. */
    static Selection prepare(ExtOverride.Binding binding, java.util.function.Supplier<Object> factory,
                             java.util.function.Supplier<ExtOverride.Binding> current,
                             java.util.function.LongSupplier clock) {
        if (binding == null || clock.getAsLong() >= binding.getDeadlineMs()) return original();
        Object prepared = factory.get();
        if (prepared == null) return original();
        ExtOverride.Binding live = current.get();
        if (live == null || !binding.getToken().equals(live.getToken())
                || clock.getAsLong() >= binding.getDeadlineMs()) return original();
        return override(prepared, binding);
    }

    /** Invokes the host once; acknowledges only after a normal return. */
    static Object run(Selection selection, HostCall call, Ack ack) throws Throwable {
        if (selection == null) throw new IllegalArgumentException("selection");
        Object result = selection.replacement == null
                ? call.proceed(false, null)
                : call.proceed(true, selection.replacement);
        if (selection.binding != null) ack.applied(selection.binding);
        return result;
    }
}
