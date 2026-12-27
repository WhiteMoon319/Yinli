package io.github.whitemoon319.yinli;

import android.app.Activity;
import android.content.Context;
import android.graphics.Rect;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.TextView;
import java.util.List;
import kotlin.Pair;
import kotlin.Unit;

/** View-only fixture. The Activity is never registered or launched and no window is shown. */
final class WindowSmoke {
    private static final class Host extends Activity {
        final FrameLayout content;
        Host(Context context) {
            attachBaseContext(new android.view.ContextThemeWrapper(context,android.R.style.Theme_DeviceDefault_NoActionBar));
            content=new FrameLayout(this);
            content.setId(android.R.id.content);
        }
        @Override public android.content.res.Resources.Theme getTheme() { return getBaseContext().getTheme(); }
        @Override public Context getApplicationContext() { return getBaseContext(); }
        @Override public Object getSystemService(String name) { return getBaseContext().getSystemService(name); }
        @Override public WindowManager getWindowManager() { return (WindowManager)getSystemService(WINDOW_SERVICE); }
        @Override public <T extends View> T findViewById(int id) { return content.findViewById(id); }
    }
    private static void check(boolean value,String label) {
        if (!value) throw new AssertionError(label);
    }
    private static int dp(View view,int value) {
        return Math.round(view.getResources().getDisplayMetrics().density*value);
    }
    private static void layout(View root,int width,int height) {
        int w=dp(root,width), h=dp(root,height);
        root.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));
        root.layout(0,0,w,h);
    }
    private static TextView label(View root,String text) {
        if (root instanceof TextView && text.contentEquals(((TextView)root).getText())) return (TextView)root;
        if (root instanceof ViewGroup) {
            ViewGroup group=(ViewGroup)root;
            for (int i=0;i<group.getChildCount();i++) {
                TextView child=label(group.getChildAt(i),text);
                if (child!=null) return child;
            }
        }
        return null;
    }
    private static Rect bounds(ViewGroup root,View view) {
        Rect rect=new Rect(0,0,view.getWidth(),view.getHeight());
        root.offsetDescendantRectToMyCoords(view,rect);
        return rect;
    }
    static void run(Context ctx) {
        Host host=new Host(ctx);
        FrameLayout content=host.content;
        View original=new View(host);
        original.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        content.addView(original);
        int[] taps={0,0,0};
        ListeningHome home=new ListeningHome(host,()->{taps[0]++;return Unit.INSTANCE;},
                ()->{taps[1]++;return Unit.INSTANCE;},()->{taps[2]++;return Unit.INSTANCE;},
                List.of(new Pair<>("首页",new View(host)),new Pair<>("我的",new View(host))));
        HostShell shell=new HostShell(host,original,home,()->Unit.INSTANCE,()->Unit.INSTANCE);
        // Never resume the home. This keeps notification and playback discovery off.
        shell.show();
        check(original.getVisibility()==View.INVISIBLE && original.getImportantForAccessibility()==View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS,
                "host content still active");
        for (int[] size:new int[][]{{380,760},{660,296},{380,760}}) {
            layout(content,size[0],size[1]);
            Rect first=bounds(content,label(home,"首页")), last=bounds(content,label(home,"我的"));
            check(first.right<=last.left && first.height()>=dp(home,44) && last.bottom<=content.getHeight(),"home routes clipped");
        }
        label(home,"原首页  ›").callOnClick();
        label(home,"完整队列  ›").callOnClick();
        check(taps[0]==1 && taps[1]==0 && taps[2]==1,"home actions");
        shell.close();shell.close();
        check(content.getChildCount()==1 && original.getVisibility()==View.VISIBLE &&
                original.getImportantForAccessibility()==View.IMPORTANT_FOR_ACCESSIBILITY_YES,"host content not restored");
        System.out.println("PASS offscreen listening home, portrait and landscape, host visibility and accessibility restore");
    }
}
