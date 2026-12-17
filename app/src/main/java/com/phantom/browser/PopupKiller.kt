package com.phantom.browser

/**
 * Generates JavaScript to inject into pages for killing overlays,
 * popups, redirect scripts, and anti-adblock detectors.
 */
object PopupKiller {

    /**
     * Aggressive JS that runs on every page load to neutralize popups,
     * overlays, redirect hijacking, and anti-adblock walls.
     */
    fun getKillScript(): String = """
    (function() {
        'use strict';

        // ===== 1. BLOCK WINDOW.OPEN COMPLETELY =====
        const _origOpen = window.open;
        window.open = function() {
            console.log('[Phantom] Blocked window.open');
            return null;
        };

        // ===== 2. NEUTRALIZE POPUP/REDIRECT EVENT LISTENERS =====
        const _origAddEventListener = EventTarget.prototype.addEventListener;
        EventTarget.prototype.addEventListener = function(type, listener, options) {
            // Block click handlers on body/document that do redirects
            if ((type === 'click' || type === 'mousedown' || type === 'mouseup' ||
                 type === 'touchstart' || type === 'touchend' || type === 'pointerdown') &&
                (this === document || this === document.body || this === window)) {
                const listenerStr = listener.toString();
                if (listenerStr.includes('window.open') ||
                    listenerStr.includes('location.href') ||
                    listenerStr.includes('location.assign') ||
                    listenerStr.includes('location.replace') ||
                    listenerStr.includes('.click()') ||
                    listenerStr.includes('createElement') && listenerStr.includes('href')) {
                    console.log('[Phantom] Blocked suspicious ' + type + ' listener on ' + this.constructor.name);
                    return;
                }
            }
            return _origAddEventListener.call(this, type, listener, options);
        };

        // ===== 3. BLOCK ONCLICK HIJACKING =====
        Object.defineProperty(HTMLElement.prototype, 'onclick', {
            set: function(handler) {
                if (this === document.body || this === document.documentElement) {
                    const handlerStr = handler ? handler.toString() : '';
                    if (handlerStr.includes('window.open') ||
                        handlerStr.includes('location') ||
                        handlerStr.includes('click()')) {
                        console.log('[Phantom] Blocked onclick hijack on body/html');
                        return;
                    }
                }
                this._phantom_onclick = handler;
            },
            get: function() {
                return this._phantom_onclick;
            }
        });

        // ===== 4. PREVENT LOCATION HIJACKING =====
        let _allowedNavigation = false;
        const _origLocation = window.location;

        // Block assignment to location from non-user-initiated contexts
        const locationHandler = {
            set: function(obj, prop, value) {
                if (prop === 'href' || prop === 'assign' || prop === 'replace') {
                    // Check if this is a user-initiated navigation
                    if (!_allowedNavigation) {
                        const stack = new Error().stack || '';
                        if (!stack.includes('phantom_user_nav')) {
                            console.log('[Phantom] Blocked location redirect to: ' + value);
                            return true;
                        }
                    }
                }
                return Reflect.set(obj, prop, value);
            }
        };

        // ===== 5. KILL OVERLAY/MODAL POPUPS =====
        function killOverlays() {
            // Remove fixed/absolute positioned overlays that cover the page
            const allElements = document.querySelectorAll('*');
            allElements.forEach(el => {
                const style = window.getComputedStyle(el);
                const zIndex = parseInt(style.zIndex) || 0;

                if ((style.position === 'fixed' || style.position === 'absolute') &&
                    zIndex > 999) {

                    const rect = el.getBoundingClientRect();
                    const isFullscreen = rect.width > window.innerWidth * 0.7 &&
                                        rect.height > window.innerHeight * 0.7;
                    const isOverlay = style.backgroundColor.includes('rgba') &&
                                     parseFloat(style.opacity) < 1;

                    // Check if it looks like an ad overlay
                    const hasAdIndicators = el.innerHTML.includes('ad') ||
                        el.className.toString().match(/modal|overlay|popup|interstitial|lightbox|backdrop/i) ||
                        el.id.match(/modal|overlay|popup|interstitial|lightbox|backdrop/i);

                    if ((isFullscreen || isOverlay) && (hasAdIndicators || zIndex > 9999)) {
                        el.remove();
                        console.log('[Phantom] Removed overlay element');
                    }
                }
            });

            // Remove elements that block scrolling
            if (document.body) {
                if (document.body.style.overflow === 'hidden' ||
                    document.body.style.overflowY === 'hidden') {
                    document.body.style.overflow = 'auto';
                    document.body.style.overflowY = 'auto';
                }
            }
            if (document.documentElement) {
                if (document.documentElement.style.overflow === 'hidden') {
                    document.documentElement.style.overflow = 'auto';
                }
            }
        }

        // ===== 6. BLOCK NOTIFICATION PERMISSION REQUESTS =====
        if (window.Notification) {
            window.Notification.requestPermission = function() {
                console.log('[Phantom] Blocked notification permission request');
                return Promise.resolve('denied');
            };
        }

        // ===== 7. NEUTRALIZE ANTI-ADBLOCK DETECTION =====
        // Create fake ad elements that anti-adblock scripts check for
        function spoofAds() {
            const fakeAd = document.createElement('div');
            fakeAd.className = 'adsbox ad-placeholder ad_wrapper';
            fakeAd.id = 'ad-container';
            fakeAd.style.cssText = 'position:absolute;left:-9999px;height:1px;width:1px;';
            fakeAd.innerHTML = '<div class="ads ad adsense google-ad"></div>';
            if (document.body) {
                document.body.appendChild(fakeAd);
            }

            // Spoof common adblock detection variables
            window.adBlockDetected = false;
            window.adblockDetected = false;
            window.adBlockerDetected = false;
            window.canRunAds = true;
            window.isAdBlockActive = false;
        }

        // ===== 8. BLOCK IFRAMES USED FOR ADS =====
        const _origCreateElement = document.createElement.bind(document);
        document.createElement = function(tagName) {
            const el = _origCreateElement(tagName);
            if (tagName.toLowerCase() === 'iframe') {
                const _origSetAttribute = el.setAttribute.bind(el);
                el.setAttribute = function(name, value) {
                    if (name === 'src' && isAdUrl(value)) {
                        console.log('[Phantom] Blocked ad iframe: ' + value);
                        return;
                    }
                    return _origSetAttribute(name, value);
                };
            }
            return el;
        };

        function isAdUrl(url) {
            if (!url) return false;
            const adPatterns = [
                'doubleclick', 'googlesyndication', 'adserver',
                'popads', 'popcash', 'propellerads',
                'exoclick', 'juicyads', 'trafficjunky',
                'adsterra', 'adcash', 'clickadu',
                'hilltopads', 'ad-maven', 'admaven',
                '/ads/', '/ad/', 'banner',
            ];
            const lowerUrl = url.toLowerCase();
            return adPatterns.some(p => lowerUrl.includes(p));
        }

        // ===== 9. REMOVE INLINE AD SCRIPTS =====
        function removeAdScripts() {
            document.querySelectorAll('script').forEach(script => {
                const src = (script.src || '').toLowerCase();
                const content = (script.textContent || '').toLowerCase();
                if (isAdUrl(src) ||
                    content.includes('popunder') ||
                    content.includes('window.open') && content.includes('click') ||
                    content.includes('exoclick') ||
                    content.includes('popads') ||
                    content.includes('juicyads')) {
                    script.remove();
                    console.log('[Phantom] Removed ad script');
                }
            });
        }

        // ===== 10. MUTATION OBSERVER TO CATCH DYNAMIC ADS =====
        const observer = new MutationObserver(mutations => {
            for (const mutation of mutations) {
                for (const node of mutation.addedNodes) {
                    if (node.nodeType !== 1) continue;

                    // Remove ad iframes
                    if (node.tagName === 'IFRAME') {
                        const src = (node.src || '').toLowerCase();
                        if (isAdUrl(src) || !src || src === 'about:blank') {
                            const style = window.getComputedStyle(node);
                            if (parseInt(style.zIndex) > 999 ||
                                style.position === 'fixed') {
                                node.remove();
                                console.log('[Phantom] Removed dynamic ad iframe');
                            }
                        }
                    }

                    // Remove popup overlays
                    if (node.tagName === 'DIV' || node.tagName === 'SECTION') {
                        const style = window.getComputedStyle(node);
                        const zIndex = parseInt(style.zIndex) || 0;
                        if (style.position === 'fixed' && zIndex > 9999) {
                            const rect = node.getBoundingClientRect();
                            if (rect.width > window.innerWidth * 0.5 &&
                                rect.height > window.innerHeight * 0.5) {
                                node.remove();
                                console.log('[Phantom] Removed dynamic overlay');
                            }
                        }
                    }

                    // Remove ad scripts injected dynamically
                    if (node.tagName === 'SCRIPT') {
                        const src = (node.src || '').toLowerCase();
                        if (isAdUrl(src)) {
                            node.remove();
                            console.log('[Phantom] Removed dynamic ad script');
                        }
                    }
                }
            }
        });

        // ===== 11. BLOCK HISTORY MANIPULATION (back-button hijacking) =====
        const _origPushState = history.pushState;
        const _origReplaceState = history.replaceState;
        let pushCount = 0;

        history.pushState = function() {
            pushCount++;
            if (pushCount > 3) {
                console.log('[Phantom] Blocked excessive history.pushState');
                return;
            }
            return _origPushState.apply(this, arguments);
        };

        // Reset counter periodically
        setInterval(() => { pushCount = 0; }, 5000);

        // ===== 12. BLOCK VIBRATION API (used by scam popups) =====
        navigator.vibrate = function() { return false; };

        // ===== 13. BLOCK FULLSCREEN API ABUSE =====
        const _origRequestFullscreen = Element.prototype.requestFullscreen;
        Element.prototype.requestFullscreen = function() {
            // Only allow on video elements
            if (this.tagName === 'VIDEO') {
                return _origRequestFullscreen.call(this);
            }
            console.log('[Phantom] Blocked non-video fullscreen request');
            return Promise.reject(new Error('Blocked'));
        };

        // ===== INITIALIZE =====
        if (document.readyState === 'loading') {
            document.addEventListener('DOMContentLoaded', () => {
                spoofAds();
                killOverlays();
                removeAdScripts();
                observer.observe(document.body || document.documentElement, {
                    childList: true, subtree: true
                });
            });
        } else {
            spoofAds();
            killOverlays();
            removeAdScripts();
            if (document.body || document.documentElement) {
                observer.observe(document.body || document.documentElement, {
                    childList: true, subtree: true
                });
            }
        }

        // ===== 14. VIDEO PLAYER PROTECTION =====
        function protectVideoPlayers() {
            document.querySelectorAll('video').forEach(video => {
                const videoRect = video.getBoundingClientRect();
                if (videoRect.width < 50 || videoRect.height < 50) return;

                let container = video.parentElement;
                for (let i = 0; i < 5 && container; i++) {
                    container.querySelectorAll('div, a, span').forEach(el => {
                        if (el === video || el.contains(video)) return;
                        const style = window.getComputedStyle(el);
                        const elRect = el.getBoundingClientRect();

                        if ((style.position === 'absolute' || style.position === 'fixed') &&
                            parseFloat(style.opacity) <= 0.01 &&
                            elRect.width > videoRect.width * 0.5 &&
                            elRect.height > videoRect.height * 0.5) {
                            el.remove();
                            console.log('[Phantom] Removed click-catcher overlay on video');
                        }

                        if (el.tagName === 'A' && style.position === 'absolute' &&
                            (elRect.width > 100 && elRect.height > 100)) {
                            const href = (el.href || '').toLowerCase();
                            if (href && !href.includes(window.location.hostname)) {
                                el.remove();
                                console.log('[Phantom] Removed ad link overlay on video');
                            }
                        }
                    });
                    container = container.parentElement;
                }

                video.setAttribute('controls', 'true');
                video.style.position = 'relative';
                video.style.zIndex = '9999';
            });
        }

        // ===== 15. EXPOSE VIDEO FOR PIP =====
        function notifyVideoState() {
            const videos = document.querySelectorAll('video');
            videos.forEach(video => {
                if (video._phantomBound) return;
                video._phantomBound = true;
                video.addEventListener('play', () => {
                    if (window.PhantomBridge) {
                        window.PhantomBridge.onVideoPlay(
                            video.videoWidth || 0,
                            video.videoHeight || 0
                        );
                    }
                });
                video.addEventListener('pause', () => {
                    if (window.PhantomBridge) {
                        window.PhantomBridge.onVideoPause();
                    }
                });
            });

            document.querySelectorAll('iframe').forEach(iframe => {
                try {
                    const iframeDoc = iframe.contentDocument || iframe.contentWindow.document;
                    if (iframeDoc) {
                        iframeDoc.querySelectorAll('video').forEach(video => {
                            if (video._phantomBound) return;
                            video._phantomBound = true;
                            video.addEventListener('play', () => {
                                if (window.PhantomBridge) {
                                    window.PhantomBridge.onVideoPlay(
                                        video.videoWidth || 0,
                                        video.videoHeight || 0
                                    );
                                }
                            });
                        });
                    }
                } catch(e) {}
            });
        }

        // Re-run overlay killer periodically for persistent popups
        setInterval(killOverlays, 2000);
        setInterval(protectVideoPlayers, 3000);
        setInterval(notifyVideoState, 4000);
        setTimeout(protectVideoPlayers, 1500);
        setTimeout(notifyVideoState, 2000);

        console.log('[Phantom] Shield active');
    })();
    """.trimIndent()

    /**
     * CSS injection to hide common ad elements via selectors.
     */
    fun getAdHideCSS(): String = """
        /* Hide common ad containers */
        [class*="ad-"]:not([class*="add"]):not([class*="addr"]):not([class*="admin"]):not(video):not([class*="player"]),
        [class*="ads-"]:not(video):not([class*="player"]),
        [id*="ad-"]:not([id*="add"]):not([id*="addr"]):not([id*="admin"]):not(video):not([id*="player"]),
        [class*="popup"]:not([class*="player"]):not(video),
        [class*="overlay"]:not([class*="player"]):not([class*="video"]),
        [class*="interstitial"],
        [class*="adsbygoogle"],
        [class*="adbox"],
        [class*="adwrapper"],
        [class*="ad_wrapper"],
        [class*="ad-wrapper"],
        [class*="banner-ad"],
        [class*="sponsored-"],
        [data-ad],
        [data-ads],
        [data-ad-slot],
        iframe[src*="doubleclick"],
        iframe[src*="googlesyndication"],
        iframe[src*="adserver"],
        iframe[src*="popads"],
        iframe[src*="exoclick"],
        iframe[src*="juicyads"],
        a[href*="popads.net"],
        a[href*="popcash.net"],
        a[href*="juicyads.com"],
        a[href*="exoclick.com"],
        a[href*="trafficjunky.com"],
        div[class*="push-notification"],
        div[id*="push-notification"] {
            display: none !important;
            visibility: hidden !important;
            height: 0 !important;
            width: 0 !important;
            overflow: hidden !important;
            pointer-events: none !important;
            position: absolute !important;
            left: -9999px !important;
        }

        /* Ensure body is scrollable */
        body, html {
            overflow: auto !important;
        }
    """.trimIndent()
}
