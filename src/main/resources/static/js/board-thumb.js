// 글목록 썸네일 공통 처리: 이미지 · GIF 배지 · 영상(첫 프레임 + 재생 배지 + 마우스 호버 무음 미리보기)
$(document).ready(function() {
    $(".board-list-item").each(function() {
        const $item = $(this);
        const $thumb = $item.find(".board-list-thumb");
        if ($thumb.length === 0) {
            return;
        }
        const content = $item.find(".board-content").text();
        if (!content || !content.trim()) {
            return;
        }

        const $parsed = $("<div>").html(content);
        const $firstMedia = $parsed.find("img, video, iframe").first();
        if ($firstMedia.length === 0) {
            return;
        }

        const tag = $firstMedia.prop("tagName").toLowerCase();

        if (tag === "iframe") {
            const rawSrc = ($firstMedia.attr("src") || "").trim();
            const ytMatch = rawSrc.match(/^https:\/\/(?:www\.)?youtube(?:-nocookie)?\.com\/embed\/([A-Za-z0-9_-]{11})(?:\?|$)/);
            if (!ytMatch) {
                return;
            }
            const imgEl = document.createElement("img");
            imgEl.src = "https://i.ytimg.com/vi/" + ytMatch[1] + "/hqdefault.jpg";
            imgEl.alt = "YouTube 썸네일";
            imgEl.loading = "lazy";

            $thumb
                .append(imgEl)
                .append('<span class="thumb-play-overlay" aria-hidden="true">▶</span>')
                .append('<span class="thumb-media-badge is-youtube">YouTube</span>')
                .addClass("has-thumb is-video-thumb");
            return;
        }

        if (tag === "video") {
            const rawSrc = ($firstMedia.attr("src") || "").trim();
            if (!rawSrc) {
                return;
            }
            // #t=0.1로 iOS Safari 포함 브라우저에서 첫 프레임을 썸네일로 표시 (전체 다운로드 없이 메타데이터만 로드)
            const previewSrc = rawSrc.includes("#") ? rawSrc : rawSrc + "#t=0.1";
            const videoEl = document.createElement("video");
            videoEl.src = previewSrc;
            videoEl.muted = true;
            videoEl.loop = true;
            videoEl.playsInline = true;
            videoEl.preload = "metadata";
            videoEl.className = "board-thumb-video";

            $thumb
                .append(videoEl)
                .append('<span class="thumb-play-overlay" aria-hidden="true">▶</span>')
                .append('<span class="thumb-media-badge">영상</span>')
                .addClass("has-thumb is-video-thumb");

            // 마우스 올리면 무음 미리보기 재생, 떼면 일시정지
            $item.on("mouseenter", function() {
                $thumb.addClass("is-playing");
                const p = videoEl.play();
                if (p && typeof p.catch === "function") {
                    p.catch(() => {});
                }
            }).on("mouseleave", function() {
                videoEl.pause();
                $thumb.removeClass("is-playing");
            });
            return;
        }

        // 이미지 (JPG / PNG / GIF / WebP)
        const src = ($firstMedia.attr("src") || "").trim();
        const isGif = /\.gif(\?|#|$)/i.test(src) || /^data:image\/gif/i.test(src);
        const $thumbImg = $firstMedia.clone().removeAttr("style width height").attr("loading", "lazy");
        $thumb.append($thumbImg).addClass("has-thumb");
        if (isGif) {
            $thumb.append('<span class="thumb-media-badge">GIF</span>');
        }
    });
});
