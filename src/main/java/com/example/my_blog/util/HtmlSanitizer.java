package com.example.my_blog.util;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.safety.Safelist;

import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Quill 2 / R2 미디어 서식을 보존하면서 스크립트·이벤트 핸들러·위험 프로토콜(XSS)을 제거하는 서버 측 HTML 살균기.
 */
public final class HtmlSanitizer {

    private static final Safelist BOARD_SAFELIST = buildSafelist();

    // 기존 Base64 이미지 호환은 안전한 래스터 포맷만 허용 (data:image/svg+xml·data:text/html 차단)
    private static final Pattern SAFE_DATA_IMAGE_URI =
            Pattern.compile("^data:image/(jpeg|jpg|png|gif|webp);base64,[A-Za-z0-9+/=\\s]+$", Pattern.CASE_INSENSITIVE);

    // iframe은 공식 YouTube embed URL(11자리 영상 ID + 선택적 start 초 파라미터)만 화이트리스트 허용
    private static final Pattern SAFE_YOUTUBE_EMBED_URL =
            Pattern.compile("^https://(?:www\\.)?youtube(?:-nocookie)?\\.com/embed/([A-Za-z0-9_-]{11})(?:\\?start=([0-9]{1,6}))?$");

    // 인라인 style은 Quill 색상·정렬 속성만 허용 (url(), expression(), position:fixed 등 CSS 공격 차단)
    private static final Set<String> ALLOWED_CSS_PROPS = Set.of("color", "background-color", "text-align");
    private static final Pattern SAFE_CSS_VALUE =
            Pattern.compile("^[#a-zA-Z0-9(),.%\\s-]+$");

    private HtmlSanitizer() {
    }

    private static Safelist buildSafelist() {
        return Safelist.relaxed()
                .addTags("s", "hr", "video", "source", "iframe")
                .addAttributes("p", "class", "style")
                .addAttributes("span", "class", "style")
                .addAttributes("div", "class", "style")
                .addAttributes("strong", "style")
                .addAttributes("em", "style")
                .addAttributes("u", "style")
                .addAttributes("s", "style")
                .addAttributes("h1", "class")
                .addAttributes("h2", "class")
                .addAttributes("h3", "class")
                .addAttributes("h4", "class")
                .addAttributes("blockquote", "class")
                .addAttributes("ol", "class")
                .addAttributes("ul", "class")
                .addAttributes("li", "class")
                .addAttributes("pre", "class")
                .addAttributes("code", "class")
                .addAttributes("img", "class")
                .addAttributes("video", "src", "controls", "playsinline", "preload", "class")
                .addAttributes("source", "src", "type")
                .addAttributes("iframe", "src", "class", "title", "allow", "allowfullscreen", "loading", "referrerpolicy", "frameborder")
                .addAttributes("a", "target")
                .addProtocols("img", "src", "http", "https", "data")
                .addProtocols("video", "src", "http", "https")
                .addProtocols("source", "src", "http", "https")
                .addProtocols("iframe", "src", "https")
                .addEnforcedAttribute("a", "rel", "noopener noreferrer");
    }

    public static String sanitize(String rawHtml) {
        if (rawHtml == null || rawHtml.isBlank()) {
            return "";
        }

        // baseUri를 넘기지 않으면 상대경로가 비워질 수 있으므로 preserveRelativeLinks 활성화
        String cleaned = Jsoup.clean(rawHtml, "https://cocomi.cloud", BOARD_SAFELIST,
                new Document.OutputSettings().prettyPrint(false));

        Document doc = Jsoup.parseBodyFragment(cleaned);
        doc.outputSettings().prettyPrint(false);

        // 1. data: URI 이미지 중 SVG/HTML 등 위험 페이로드 제거
        for (Element img : doc.select("img[src]")) {
            String src = img.attr("src").trim();
            if (src.toLowerCase(Locale.ROOT).startsWith("data:") && !SAFE_DATA_IMAGE_URI.matcher(src).matches()) {
                img.remove();
            }
        }

        // 2. video 태그는 자동재생·스크립트 우회를 막고 안전한 재생 속성 고정
        for (Element video : doc.select("video")) {
            video.attr("controls", "");
            video.attr("playsinline", "");
            if (!video.hasAttr("preload")) {
                video.attr("preload", "metadata");
            }
        }

        // 3. iframe은 공식 YouTube embed URL만 통과시키고 안전한 재생 속성으로 정규화 (그 외 외부 iframe 전면 삭제)
        for (Element iframe : doc.select("iframe")) {
            String src = iframe.attr("src").trim();
            var matcher = SAFE_YOUTUBE_EMBED_URL.matcher(src);
            if (!matcher.matches()) {
                iframe.remove();
                continue;
            }
            String videoId = matcher.group(1);
            String startSec = matcher.group(2);
            String normalizedSrc = "https://www.youtube.com/embed/" + videoId
                    + (startSec != null ? "?start=" + startSec : "");
            iframe.attr("src", normalizedSrc);
            iframe.attr("class", "cocomi-youtube-embed");
            iframe.attr("title", "YouTube video player");
            iframe.attr("frameborder", "0");
            iframe.attr("loading", "lazy");
            iframe.attr("referrerpolicy", "strict-origin-when-cross-origin");
            iframe.attr("allow", "accelerometer; autoplay; clipboard-write; encrypted-media; gyroscope; picture-in-picture; web-share");
            iframe.attr("allowfullscreen", "");
        }

        // 4. style 속성은 Quill 색상·배경색·정렬만 필터링
        for (Element el : doc.select("[style]")) {
            String safeStyle = filterSafeStyle(el.attr("style"));
            if (safeStyle.isEmpty()) {
                el.removeAttr("style");
            } else {
                el.attr("style", safeStyle);
            }
        }

        return doc.body().html();
    }

    private static String filterSafeStyle(String rawStyle) {
        if (rawStyle == null || rawStyle.isBlank()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (String decl : rawStyle.split(";")) {
            int colon = decl.indexOf(':');
            if (colon <= 0) {
                continue;
            }
            String prop = decl.substring(0, colon).trim().toLowerCase(Locale.ROOT);
            String val = decl.substring(colon + 1).trim();
            String valLower = val.toLowerCase(Locale.ROOT);
            if (!ALLOWED_CSS_PROPS.contains(prop)) {
                continue;
            }
            if (val.isEmpty() || valLower.contains("url(") || valLower.contains("expression(")
                    || !SAFE_CSS_VALUE.matcher(val).matches()) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append("; ");
            }
            sb.append(prop).append(": ").append(val);
        }
        return sb.toString();
    }
}
