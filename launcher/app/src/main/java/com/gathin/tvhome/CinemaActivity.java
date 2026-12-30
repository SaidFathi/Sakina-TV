package com.gathin.tvhome;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.*;
import android.webkit.*;
import android.widget.*;
import java.util.Collections;

/** Private TV surface for the cinema library. No native JS bridge or external intents. */
public final class CinemaActivity extends Activity {
    private FrameLayout root;
    private WebView web;
    private ProgressBar progress;
    private View full;
    private WebChromeClient.CustomViewCallback fullCallback;
    private AlertDialog error;
    private String entry;
    private boolean navigatedBack;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        Cinamana.configure(this);
        if(!Cinamana.enabled()){finish();return;}
        entry=CinaNames.page(getIntent().getDataString());
        if(entry==null){finish();return;}
        root=new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        setContentView(root);
        open();
    }

    @SuppressLint("SetJavaScriptEnabled")
    private void open(){
        root.removeAllViews();
        try { web=new WebView(this); }
        catch(RuntimeException e){failed();return;}
        web.setBackgroundColor(Color.BLACK);
        web.setFocusable(true);
        web.setFocusableInTouchMode(true);
        root.addView(web,new FrameLayout.LayoutParams(-1,-1));
        progress=new ProgressBar(this);
        root.addView(progress,new FrameLayout.LayoutParams(-2,-2,Gravity.CENTER));
        WebSettings s=web.getSettings();
        s.setJavaScriptEnabled(true);
        if(entry.startsWith(CinaNames.BASE+"videos.html?")||entry.startsWith(CinaNames.BASE+"iptv.html?"))
            s.setCacheMode(WebSettings.LOAD_NO_CACHE);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setJavaScriptCanOpenWindowsAutomatically(false);
        web.setWebViewClient(new WebViewClient(){
            // Only the local TV shelf endpoint receives a read-only, child-filtered response.
            // The device credential is never passed to the page, child frames or media hosts.
            @Override public WebResourceResponse shouldInterceptRequest(WebView view,WebResourceRequest request){
                if(request.isForMainFrame()||!"GET".equals(request.getMethod())||
                   !(CinaNames.BASE+"manage/tv-shelf").equals(request.getUrl().toString())||
                   !"1".equals(request.getRequestHeaders().get("X-Sakina-Shelf")) &&
                   !"1".equals(request.getRequestHeaders().get("x-sakina-shelf")))return null;
                byte[] bytes;
                int code=200;
                try{bytes=CinemaDesk.shelf(CinemaActivity.this);}
                catch(Exception ex){bytes=new byte[0];code=503;}
                return new WebResourceResponse("application/json","UTF-8",code,code==200?"OK":"Unavailable",
                    Collections.singletonMap("Cache-Control","no-store"),new java.io.ByteArrayInputStream(bytes));
            }
            @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest req){
                Uri uri=req.getUrl();
                if(!req.isForMainFrame())return !("https".equalsIgnoreCase(uri.getScheme())||"about:blank".equals(uri.toString()));
                if(req.hasGesture() && CinaNames.appleMovie(uri.toString())){
                    CinemaDesk.apple(CinemaActivity.this,uri.toString());
                    return true;
                }
                return CinaNames.page(uri.toString())==null;
            }
            @Override public void onPageFinished(WebView v,String url){
                if(v!=web||CinaNames.page(url)==null)return;
                progress.setVisibility(View.GONE);
                v.evaluateJavascript(INSTALL,null);
            }
            @Override public void onReceivedError(WebView v,WebResourceRequest r,WebResourceError e){
                if(v==web&&r.isForMainFrame())failed();
            }
            @Override public void onReceivedHttpError(WebView v,WebResourceRequest r,WebResourceResponse res){
                if(v==web&&r.isForMainFrame()&&res.getStatusCode()>=400)failed();
            }
            @Override public boolean onRenderProcessGone(WebView v,RenderProcessGoneDetail detail){
                if(v==web){release();failed();}
                return true;
            }
        });
        web.setWebChromeClient(new WebChromeClient(){
            @Override public void onShowCustomView(View v,CustomViewCallback cb){
                if(full!=null||web==null){cb.onCustomViewHidden();return;}
                full=v; fullCallback=cb;
                root.addView(v,new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER));
                v.requestFocus();
            }
            @Override public void onHideCustomView(){exitFull();}
        });
        web.requestFocus();
        web.loadUrl(entry, Collections.singletonMap("Referer","https://"+getPackageName()+"/"));
    }
    private void exitFull(){
        if(full==null)return;
        root.removeView(full);
        WebChromeClient.CustomViewCallback cb=fullCallback;
        full=null;fullCallback=null;
        cb.onCustomViewHidden();
        if(web!=null)web.requestFocus();
    }
    private void failed(){
        if(isFinishing()||isDestroyed()||error!=null)return;
        error=new AlertDialog.Builder(this).setTitle("سينمانا")
            .setMessage("تعذّر تحميل المكتبة. تحقّق من الاتصال بالإنترنت.")
            .setPositiveButton("إعادة المحاولة",(d,i)->{error=null;release();open();})
            .setNegativeButton("رجوع",(d,i)->finish()).setOnCancelListener(d->finish()).show();
    }
    @Override public void onBackPressed(){
        if(full!=null){exitFull();return;}
        if(web==null){finish();return;}
        if(navigatedBack)return;
        navigatedBack=true;
        web.evaluateJavascript("""
            (()=>{
              if(!document.body?.matches('.modal-open,.tv-playing'))return false;
              document.dispatchEvent(new KeyboardEvent('keydown',{key:'Escape',bubbles:true,cancelable:true}));
              return true;
            })()
            """,handled->{
                navigatedBack=false;
                if(web==null||isFinishing()||"true".equals(handled))return;
                if(web.canGoBack())web.goBack();else finish();
            });
    }
    @Override public boolean dispatchKeyEvent(KeyEvent event){
        if(web!=null&&full==null){
            int key=event.getKeyCode();
            String action=switch(key){
                case KeyEvent.KEYCODE_MEDIA_PLAY -> "play";
                case KeyEvent.KEYCODE_MEDIA_PAUSE -> "pause";
                case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> "toggle";
                case KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> "ahead";
                case KeyEvent.KEYCODE_MEDIA_REWIND -> "rewind";
                case KeyEvent.KEYCODE_CHANNEL_UP -> "ChannelUp";
                case KeyEvent.KEYCODE_CHANNEL_DOWN -> "ChannelDown";
                default -> null;
            };
            if(action!=null){
                if(event.getAction()==KeyEvent.ACTION_DOWN&&event.getRepeatCount()==0)
                    web.evaluateJavascript("window.sakinaMedia?.('"+action+"')",null);
                return true;
            }
            if(key==KeyEvent.KEYCODE_DPAD_CENTER){
                return super.dispatchKeyEvent(new KeyEvent(event.getDownTime(),event.getEventTime(),
                    event.getAction(), KeyEvent.KEYCODE_ENTER,event.getRepeatCount(),event.getMetaState(),
                    event.getDeviceId(),event.getScanCode(),event.getFlags(),event.getSource()));
            }
        }
        return super.dispatchKeyEvent(event);
    }
    @Override protected void onResume(){super.onResume();if(web!=null)web.onResume();}
    @Override protected void onPause(){
        if(web!=null){web.evaluateJavascript("window.sakinaMedia?.('pause')",null);web.onPause();}
        super.onPause();
    }
    private void release(){
        exitFull();
        WebView old=web;web=null;
        if(old!=null){root.removeView(old);old.destroy();}
    }
    @Override protected void onDestroy(){
        if(error!=null)error.dismiss();
        release();
        super.onDestroy();
    }
    private static final String INSTALL="""
        (()=>{
          if(window.sakinaMedia)return;
          const style=document.createElement('style');
          style.textContent=`
            #tvMode,a[target="_blank"]{display:none!important}
            body.tv-mode .modal__panel{width:min(96vw,130vh);max-width:none;max-height:98vh}
            .tv-mode .modal__close{top:auto;bottom:12px;left:12px;right:auto}
            .tv-mode .modal__actions{flex-wrap:wrap}
            #sakinaFull{position:absolute;bottom:12px;left:66px;z-index:3;height:40px;min-height:40px;font-size:15px;padding:2px 16px}
            .tv-mode .modal__info{padding-left:180px}
            .tv-mode .modal__close:focus,#sakinaFull:focus{outline:3px solid white;outline-offset:3px}
            body.sakina-wide #sakinaFull{display:none}
            .tv-mode .modal__source{font-size:13px}
            body.sakina-wide .modal{padding:0}
            body.sakina-wide .modal__panel{max-height:100vh;width:min(100vw,177.77vh);border:0;border-radius:0}
            body.sakina-wide .modal__player{border-radius:0}
            body.sakina-wide .modal__info,body.sakina-wide .modal__close{display:none}
          `;
          document.head.append(style);
          const player=()=>window.YT?.get?.('modalFrame');
          window.sakinaMedia=action=>{
            if(action.startsWith('Channel')){
              document.dispatchEvent(new KeyboardEvent('keydown',{key:action,bubbles:true}));return;
            }
            if(document.body.matches('.tv-playing')){
              const v=document.getElementById('tvVideo');
              if(!v)return;
              if(action==='pause'||(action==='toggle'&&!v.paused))v.pause();
              else if(action==='play'||action==='toggle')v.play().catch(()=>{});
              return;
            }
            if(!document.body.matches('.modal-open'))return;
            const p=player();
            if(!p?.getPlayerState)return;
            if(action==='ahead'||action==='rewind')p.seekTo(Math.max(0,p.getCurrentTime()+(action==='ahead'?10:-10)),true);
            else if(action==='pause'||(action==='toggle'&&p.getPlayerState()===1))p.pauseVideo();
            else p.playVideo();
          };
          const actions=document.querySelector('.modal__actions');
          if(!actions)return;
          const wide=document.createElement('button');
          wide.id='sakinaFull';wide.type='button';wide.className='btn btn--gold btn--sm';wide.textContent='ملء الشاشة';
          wide.onclick=()=>{document.body.classList.add('sakina-wide');wide.blur()};
          actions.closest('.modal__panel').append(wide);
          const modal=document.getElementById('playerModal');
          new MutationObserver(()=>{
            document.body.classList.remove('sakina-wide');
            if(modal.classList.contains('is-open')){
              setTimeout(()=>{
                if(modal.classList.contains('is-open') && document.activeElement===document.body &&
                    !document.body.matches('.sakina-wide'))wide.focus({preventScroll:true});
              },350);
            }
          }).observe(modal,{attributes:true,attributeFilter:['aria-hidden']});
          window.addEventListener('keydown',e=>{
            if(!document.body.matches('.modal-open'))return;
            const focus=document.activeElement;
            if(document.body.matches('.sakina-wide')){
              const act={Enter:'toggle',ArrowRight:'ahead',ArrowLeft:'rewind'}[e.key];
              if(e.key==='Escape'){document.body.classList.remove('sakina-wide');wide.focus()}
              else if(act){if(!e.repeat)window.sakinaMedia(act)}
              else return;
            }else if((focus?.id==='modalClose'||focus===document.body) && ['ArrowRight','ArrowUp'].includes(e.key))wide.focus();
            else if(focus===wide && e.key==='ArrowUp')wide.focus();
            else if(focus===wide && ['ArrowLeft','ArrowDown'].includes(e.key))document.getElementById('modalClose').focus();
            else return;
            e.stopImmediatePropagation();e.preventDefault();
          },true);
        })()
        """;
}
