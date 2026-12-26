// Quill 2 초기화 및 Cloudflare R2(S3 호환) Presigned URL 직통 업로드 핸들러 (JPG·PNG·GIF·WebP·MP4·WebM·MOV)
(function() {
    const MAX_IMAGE_WIDTH = 1600;
    const RESIZE_THRESHOLD_BYTES = 2 * 1024 * 1024; // 2MB 초과 정지 이미지만 리사이즈
    const JPEG_QUALITY = 0.85;
    const MAX_IMAGE_BYTES = 10 * 1024 * 1024;       // 10MB (JPG/PNG/GIF/WebP)
    const MAX_VIDEO_BYTES = 30 * 1024 * 1024;       // 30MB (MP4/WebM/MOV)

    const IMAGE_ACCEPT = "image/jpeg,image/png,image/gif,image/webp,.jpg,.jpeg,.png,.gif,.webp";
    const VIDEO_ACCEPT = "video/mp4,video/webm,video/quicktime,.mp4,.webm,.mov";

    const EXT_TO_MIME = {
        jpg: "image/jpeg",
        jpeg: "image/jpeg",
        png: "image/png",
        gif: "image/gif",
        webp: "image/webp",
        mp4: "video/mp4",
        webm: "video/webm",
        mov: "video/quicktime"
    };

    function resolveMime(file) {
        let type = (file && file.type ? file.type.trim().toLowerCase() : "").split(";")[0].trim();
        if (type === "image/jpg") {
            type = "image/jpeg";
        }
        if (type && type !== "application/octet-stream") {
            return type;
        }
        const name = (file && file.name) ? file.name : "";
        const dot = name.lastIndexOf(".");
        if (dot >= 0 && dot < name.length - 1) {
            return EXT_TO_MIME[name.slice(dot + 1).toLowerCase()] || "";
        }
        return "";
    }

    // 대용량 정지 이미지(JPG/PNG > 2MB)만 클라이언트에서 리사이즈; GIF/WebP는 애니메이션 보존을 위해 원본 유지
    function prepareImageFile(file, mime) {
        if (mime === "image/gif" || mime === "image/webp" || file.size <= RESIZE_THRESHOLD_BYTES) {
            return Promise.resolve({ blob: file, mime: mime, name: file.name || ("image." + mime.split("/")[1]) });
        }
        return new Promise((resolve, reject) => {
            const objectUrl = URL.createObjectURL(file);
            const img = new Image();
            img.onerror = () => {
                URL.revokeObjectURL(objectUrl);
                reject(new Error("이미지를 읽는 중 오류가 발생했습니다."));
            };
            img.onload = () => {
                URL.revokeObjectURL(objectUrl);
                let width = img.naturalWidth || img.width;
                let height = img.naturalHeight || img.height;
                if (width > MAX_IMAGE_WIDTH) {
                    height = Math.round(height * (MAX_IMAGE_WIDTH / width));
                    width = MAX_IMAGE_WIDTH;
                }
                const canvas = document.createElement("canvas");
                canvas.width = width;
                canvas.height = height;
                const ctx = canvas.getContext("2d");
                if (mime === "image/jpeg") {
                    ctx.fillStyle = "#ffffff";
                    ctx.fillRect(0, 0, width, height);
                }
                ctx.drawImage(img, 0, 0, width, height);

                const outMime = (mime === "image/png") ? "image/png" : "image/jpeg";
                canvas.toBlob((blob) => {
                    if (!blob) {
                        resolve({ blob: file, mime: mime, name: file.name || "image.jpg" });
                        return;
                    }
                    // 리사이즈 결과가 오히려 크면 원본 유지
                    if (blob.size >= file.size) {
                        resolve({ blob: file, mime: mime, name: file.name || "image.jpg" });
                        return;
                    }
                    resolve({ blob: blob, mime: outMime, name: file.name || "image.jpg" });
                }, outMime, outMime === "image/jpeg" ? JPEG_QUALITY : undefined);
            };
            img.src = objectUrl;
        });
    }

    async function uploadViaPresignedUrl(blob, fileName, contentType) {
        const presignRes = await fetch("/api/media/presign", {
            method: "POST",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify({
                fileName: fileName,
                contentType: contentType,
                fileSize: blob.size
            })
        });

        let payload = null;
        try {
            payload = await presignRes.json();
        } catch (e) {
            payload = null;
        }

        if (!presignRes.ok || !payload || payload.status !== 200 || !payload.data) {
            const msg = (payload && typeof payload.data === "string")
                ? payload.data
                : "업로드 URL 발급에 실패했습니다.";
            throw new Error(msg);
        }

        const { uploadUrl, publicUrl, contentType: signedContentType, mediaType } = payload.data;

        const putRes = await fetch(uploadUrl, {
            method: "PUT",
            headers: {
                "Content-Type": signedContentType
            },
            body: blob
        });

        if (!putRes.ok) {
            throw new Error("스토리지 업로드에 실패했습니다. (HTTP " + putRes.status + ")");
        }

        return { publicUrl, mediaType };
    }

    function registerVideoBlot() {
        const BlockEmbed = Quill.import("blots/block/embed");
        class CocomiVideoBlot extends BlockEmbed {
            static create(url) {
                const node = super.create();
                node.setAttribute("src", url);
                node.setAttribute("controls", "");
                node.setAttribute("playsinline", "");
                node.setAttribute("preload", "metadata");
                node.className = "cocomi-video-embed";
                return node;
            }
            static value(node) {
                return node.getAttribute("src");
            }
        }
        CocomiVideoBlot.blotName = "video";
        CocomiVideoBlot.tagName = "video";
        Quill.register(CocomiVideoBlot, true);
    }

    function insertMediaAtCursor(quill, mediaType, publicUrl) {
        const range = quill.getSelection(true);
        const index = range ? range.index : quill.getLength();
        if (mediaType === "video") {
            quill.insertEmbed(index, "video", publicUrl, "user");
            quill.insertText(index + 1, "\n", "silent");
            quill.setSelection(index + 2, 0, "silent");
        } else {
            quill.insertEmbed(index, "image", publicUrl, "user");
            quill.setSelection(index + 1, 0, "silent");
        }
    }

    function initCocomiEditor() {
        const editorEl = document.getElementById("quill-editor");
        const contentEl = document.getElementById("content");
        if (!editorEl || !contentEl || typeof Quill === "undefined") {
            return;
        }

        registerVideoBlot();

        const statusEl = document.createElement("div");
        statusEl.id = "cocomi-upload-status";
        statusEl.className = "cocomi-upload-status d-none";
        editorEl.insertAdjacentElement("afterend", statusEl);

        let activeUploads = 0;
        function setUploadState(delta, label) {
            activeUploads = Math.max(0, activeUploads + delta);
            const isBusy = activeUploads > 0;
            if (isBusy) {
                statusEl.textContent = label || "미디어 업로드 중...";
                statusEl.classList.remove("d-none");
            } else {
                statusEl.textContent = "";
                statusEl.classList.add("d-none");
            }
            const submitBtn = document.getElementById("btn-save") || document.getElementById("btn-update");
            if (submitBtn) {
                submitBtn.disabled = isBusy;
            }
        }

        async function handleMediaFile(quill, file, expectedKind) {
            const mime = resolveMime(file);
            const isImage = ["image/jpeg", "image/png", "image/gif", "image/webp"].includes(mime);
            const isVideo = ["video/mp4", "video/webm", "video/quicktime"].includes(mime);

            if (expectedKind === "image" && !isImage) {
                throw new Error("JPG, PNG, GIF(움짤), WebP 이미지 파일만 첨부할 수 있습니다.");
            }
            if (expectedKind === "video" && !isVideo) {
                throw new Error("MP4, WebM, MOV 영상 파일만 첨부할 수 있습니다.");
            }
            if (!isImage && !isVideo) {
                throw new Error("지원하지 않는 파일 형식입니다.");
            }

            setUploadState(1, (isVideo ? "영상" : "이미지") + " 업로드 중... (" + (file.name || "파일") + ")");
            try {
                let targetBlob = file;
                let targetMime = mime;
                let targetName = file.name || (isVideo ? "video.mp4" : "image.jpg");

                if (isImage) {
                    const prepared = await prepareImageFile(file, mime);
                    targetBlob = prepared.blob;
                    targetMime = prepared.mime;
                    targetName = prepared.name;
                    if (targetBlob.size > MAX_IMAGE_BYTES) {
                        throw new Error("이미지·GIF·WebP는 최대 10MB까지 업로드할 수 있습니다.");
                    }
                } else if (targetBlob.size > MAX_VIDEO_BYTES) {
                    throw new Error("영상은 최대 30MB까지 업로드할 수 있습니다.");
                }

                const { publicUrl, mediaType } = await uploadViaPresignedUrl(targetBlob, targetName, targetMime);
                insertMediaAtCursor(quill, mediaType, publicUrl);
            } finally {
                setUploadState(-1);
            }
        }

        function openFilePicker(quill, accept, expectedKind) {
            const input = document.createElement("input");
            input.setAttribute("type", "file");
            input.setAttribute("accept", accept);
            input.click();
            input.onchange = async () => {
                const file = input.files && input.files[0];
                if (!file) {
                    return;
                }
                try {
                    await handleMediaFile(quill, file, expectedKind);
                } catch (err) {
                    alert(err.message || "파일 업로드에 실패했습니다.");
                }
            };
        }

        const quill = new Quill(editorEl, {
            theme: "snow",
            placeholder: "내용을 입력하세요 (이미지 · GIF · WebP · 영상 첨부 지원)",
            modules: {
                toolbar: {
                    container: [
                        [{ size: ["small", false, "large", "huge"] }],
                        ["bold", "italic", "underline", "strike"],
                        [{ color: [] }, { background: [] }],
                        [{ align: [] }],
                        [{ list: "ordered" }, { list: "bullet" }, "blockquote"],
                        ["link", "image", "video"],
                        ["clean"]
                    ],
                    handlers: {
                        image: function() {
                            openFilePicker(quill, IMAGE_ACCEPT, "image");
                        },
                        video: function() {
                            openFilePicker(quill, VIDEO_ACCEPT, "video");
                        }
                    }
                }
            }
        });

        // 수정 화면 진입 시 기존 저장된 HTML(이미지·GIF·WebP·영상 포함) 복원
        const initialHtml = contentEl.value;
        if (initialHtml && initialHtml.trim().length > 0) {
            quill.clipboard.dangerouslyPasteHTML(initialHtml);
        }

        // 클립보드 이미지/움짤/WebP 붙여넣기 시에도 R2 직통 업로드 적용
        quill.root.addEventListener("paste", async (e) => {
            const items = e.clipboardData && e.clipboardData.items;
            if (!items) {
                return;
            }
            for (const item of items) {
                if (item.type && (item.type.startsWith("image/") || item.type.startsWith("video/"))) {
                    e.preventDefault();
                    const file = item.getAsFile();
                    if (!file) {
                        return;
                    }
                    const kind = item.type.startsWith("video/") ? "video" : "image";
                    try {
                        await handleMediaFile(quill, file, kind);
                    } catch (err) {
                        alert(err.message || "파일 업로드에 실패했습니다.");
                    }
                    return;
                }
            }
        });

        window.cocomiEditor = {
            getHtml: function() {
                return quill.getSemanticHTML ? quill.getSemanticHTML() : quill.root.innerHTML;
            },
            isEmpty: function() {
                const text = quill.getText().trim();
                const hasMedia = quill.root.querySelector("img, video") !== null;
                return text.length === 0 && !hasMedia;
            },
            isUploading: function() {
                return activeUploads > 0;
            },
            syncToInput: function() {
                contentEl.value = this.getHtml();
            }
        };
    }

    if (document.readyState === "loading") {
        document.addEventListener("DOMContentLoaded", initCocomiEditor);
    } else {
        initCocomiEditor();
    }
})();
