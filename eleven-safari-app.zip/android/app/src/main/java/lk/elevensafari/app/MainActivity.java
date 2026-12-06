package lk.elevensafari.app;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Build;
import android.os.Bundle;
import android.view.WindowManager;
import android.webkit.WebBackForwardList;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import androidx.activity.OnBackPressedCallback;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import com.getcapacitor.BridgeActivity;
import com.getcapacitor.BridgeWebViewClient;
import com.getcapacitor.WebViewListener;
import java.util.List;

public class MainActivity extends BridgeActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        enableFullscreen();
        setupOfflineHandling();
        setupBackNavigation();
    }

    @Override
    public void onResume() {
        super.onResume();
        enableFullscreen();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            enableFullscreen();
        }
    }

    private void enableFullscreen() {
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            WindowManager.LayoutParams params = getWindow().getAttributes();
            params.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            getWindow().setAttributes(params);
        }

        WindowInsetsControllerCompat controller =
            WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        if (controller != null) {
            controller.setSystemBarsBehavior(
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            );
            controller.hide(WindowInsetsCompat.Type.systemBars());
        }
    }

    private void setupOfflineHandling() {
        if (bridge == null || bridge.getWebView() == null) {
            return;
        }

        WebView webView = bridge.getWebView();
        webView.setWebViewClient(
            new BridgeWebViewClient(bridge) {
                @Override
                public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                    List<WebViewListener> listeners = bridge.getWebViewListeners();
                    if (listeners != null) {
                        for (WebViewListener listener : listeners) {
                            listener.onReceivedError(view);
                        }
                    }

                    String errorUrl = bridge.getErrorUrl();
                    if (errorUrl != null && request != null && request.isForMainFrame()) {
                        String failingUrl = request.getUrl() != null ? request.getUrl().toString() : "";
                        if (!errorUrl.equals(failingUrl) && !errorUrl.equals(view.getUrl())) {
                            view.loadUrl(errorUrl);
                        }
                    }
                }

                @Override
                public void onReceivedHttpError(
                    WebView view,
                    WebResourceRequest request,
                    WebResourceResponse errorResponse
                ) {
                    // Only notify listeners on HTTP status errors (e.g. 404/500) so the site's own
                    // error responses stay visible instead of falsely showing the offline page.
                    List<WebViewListener> listeners = bridge.getWebViewListeners();
                    if (listeners != null) {
                        for (WebViewListener listener : listeners) {
                            listener.onReceivedHttpError(view);
                        }
                    }
                }
            }
        );

        String errorUrl = bridge.getErrorUrl();
        if (errorUrl != null && !isNetworkAvailable()) {
            webView.stopLoading();
            webView.loadUrl(errorUrl);
        }
    }

    private void setupBackNavigation() {
        getOnBackPressedDispatcher()
            .addCallback(
                this,
                new OnBackPressedCallback(true) {
                    @Override
                    public void handleOnBackPressed() {
                        WebView webView = bridge != null ? bridge.getWebView() : null;
                        if (webView == null) {
                            setEnabled(false);
                            getOnBackPressedDispatcher().onBackPressed();
                            return;
                        }

                        String currentUrl = webView.getUrl();
                        String errorUrl = bridge.getErrorUrl();
                        boolean onErrorPage = errorUrl != null && errorUrl.equals(currentUrl);

                        if (onErrorPage) {
                            WebBackForwardList history = webView.copyBackForwardList();
                            if (history.getCurrentIndex() >= 2) {
                                webView.goBackOrForward(-2);
                                return;
                            }
                            setEnabled(false);
                            getOnBackPressedDispatcher().onBackPressed();
                            return;
                        }

                        if (webView.canGoBack()) {
                            webView.goBack();
                        } else {
                            setEnabled(false);
                            getOnBackPressedDispatcher().onBackPressed();
                        }
                    }
                }
            );
    }

    private boolean isNetworkAvailable() {
        ConnectivityManager cm = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
        if (cm == null) {
            return false;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Network network = cm.getActiveNetwork();
            if (network == null) {
                return false;
            }
            NetworkCapabilities capabilities = cm.getNetworkCapabilities(network);
            return (
                capabilities != null &&
                (
                    capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                    capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
                    capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
                    capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
                )
            );
        }
        @SuppressWarnings("deprecation")
        android.net.NetworkInfo activeNetwork = cm.getActiveNetworkInfo();
        @SuppressWarnings("deprecation")
        boolean connected = activeNetwork != null && activeNetwork.isConnected();
        return connected;
    }
}
