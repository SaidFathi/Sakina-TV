package com.gathin.tvpinlock;

import org.junit.Test;
import static org.junit.Assert.*;

public class ViewingSessionTest {
    private final ViewingSession session=new ViewingSession();
    private static final String PLAYER="example.player";
    private static final String HOME="io.github.saidfathi.sakina";
    private void watch(){
        assertTrue(session.enter(PLAYER,true));
        assertFalse(session.granted());
        session.grant();
    }
    @Test public void playerActivityAndTemporaryWindowsKeepGrant(){
        watch();
        assertFalse(session.enter(PLAYER,true));
        assertFalse(session.enter("example.volume",false));
        assertFalse(session.enter(HOME,false));
        assertFalse(session.enter(PLAYER,true));
        assertEquals(PLAYER,session.current());
        assertTrue(session.granted());
    }
    @Test public void hiddenRestrictedAppCannotTakeFocusWithAnOverlay(){
        watch();
        assertFalse(session.enter("example.other",false));
        assertTrue(session.enter("example.other",true));
        assertFalse(session.granted());
    }
    @Test public void leavingForHomeEndsGrant(){
        watch();
        assertTrue(session.enter(HOME,true));
        assertFalse(session.granted());
        assertTrue(session.enter(PLAYER,true));
        assertFalse(session.granted());
    }
    @Test public void bootBroadcastAfterUnlockCannotArmAgain(){
        assertTrue(ViewingSession.newBoot(125,126,false));
        assertFalse(ViewingSession.newBoot(126,126,true));
        assertFalse(ViewingSession.newBoot(126,126,false));
        assertFalse(ViewingSession.newBoot(-1,126,false));
        assertTrue(ViewingSession.newBoot(-1,126,true));
    }
    @Test public void overlaysAreNotAppLaunches(){
        assertFalse(ViewingSession.isEntry(false,false,"android.widget.FrameLayout"));
        assertFalse(ViewingSession.isEntry(false,true,"android.widget.TextView"));
        assertFalse(ViewingSession.isEntry(false,true,"android.app.AlertDialog"));
        assertFalse(ViewingSession.isEntry(false,false,"vendor.volume.Panel"));
        assertTrue(ViewingSession.isEntry(true,false,"com.gathin.tvhome.MainActivity"));
        assertTrue(ViewingSession.isEntry(false,true,"vendor.protected.Player"));
    }
    @Test public void powerOffEndsGrant(){
        watch();
        session.reset();
        assertEquals("",session.current());
        assertFalse(session.granted());
        assertTrue(session.enter(PLAYER,true));
        assertFalse(session.granted());
    }
    @Test public void unrecognizedWindowCannotGrantAccess(){
        assertFalse(session.enter("example.notification",false));
        session.grant();
        assertFalse(session.granted());
        assertFalse(session.enter("",true));
    }
}
