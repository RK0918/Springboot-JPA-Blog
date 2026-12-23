// Quill 2 초기화 및 이미지 업로드 시 클라이언트 자동 리사이즈/압축 핸들러
(function() {
    const MAX_IMAGE_WIDTH = 1200;
    const JPEG_QUALITY = 0.82;
    const MAX_RAW_FILE_BYTES = 15 * 1024 * 1024;
    const MAX_GIF_BYTES = 5 * 1024 * 1024;

    function compressImageToDataUrl(file) {
        return new Promise((resolve, reject) => {
            if (!file || !file.type || !file.type.startsWith("image/")) {
                reject(new Error("이미지 파일만 첨부할 수 있습니다."));
                return;
            }
            if (file.size > MAX_RAW_FILE_BYTES) {
                reject(new Error("이미지 용량은 최대 15MB까지 첨부할 수 있습니다."));
                return;
            }

            const reader = new FileReader();
            reader.onerror = () => reject(new Error("이미지를 읽는 중 오류가 발생했습니다."));
            reader.onload = (e) => {
                const rawDataUrl = e.target.result;
                // 움짤(GIF)은 애니메이션 보존을 위해 용량 제한 내에서 원본 유지
                if (file.type === "image/gif") {
                    if (file.size > MAX_GIF_BYTES) {
                        reject(new Error("GIF 이미지는 최대 5MB까지 첨부할 수 있습니다."));
                        return;
                    }
                    resolve(rawDataUrl);
                    return;
                }

                const img = new Image();
                img.onerror = () => reject(new Error("지원하지 않는 이미지 형식입니다."));
                img.onload = () => {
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
                    // 투명 PNG를 JPEG로 변환할 때 검은 배경이 되지 않도록 흰색으로 채움
                    ctx.fillStyle = "#ffffff";
                    ctx.fillRect(0, 0, width, height);
                    ctx.drawImage(img, 0, 0, width, height);

                    resolve(canvas.toDataURL("image/jpeg", JPEG_QUALITY));
                };
                img.src = rawDataUrl;
            };
            reader.readAsDataURL(file);
        });
    }

    function insertImageAtCursor(quill, dataUrl) {
        const range = quill.getSelection(true);
        const index = range ? range.index : quill.getLength();
        quill.insertEmbed(index, "image", dataUrl, "user");
        quill.setSelection(index + 1, 0, "silent");
    }

    function initCocomiEditor() {
        const editorEl = document.getElementById("quill-editor");
        const contentEl = document.getElementById("content");
        if (!editorEl || !contentEl || typeof Quill === "undefined") {
            return;
        }

        const quill = new Quill(editorEl, {
            theme: "snow",
            placeholder: "내용을 입력하세요",
            modules: {
                toolbar: {
                    container: [
                        [{ size: ["small", false, "large", "huge"] }],
                        ["bold", "italic", "underline", "strike"],
                        [{ color: [] }, { background: [] }],
                        [{ align: [] }],
                        [{ list: "ordered" }, { list: "bullet" }, "blockquote"],
                        ["link", "image"],
                        ["clean"]
                    ],
                    handlers: {
                        image: function() {
                            const input = document.createElement("input");
                            input.setAttribute("type", "file");
                            input.setAttribute("accept", "image/*");
                            input.click();
                            input.onchange = async () => {
                                const file = input.files && input.files[0];
                                if (!file) {
                                    return;
                                }
                                try {
                                    const dataUrl = await compressImageToDataUrl(file);
                                    insertImageAtCursor(quill, dataUrl);
                                } catch (err) {
                                    alert(err.message || "이미지 첨부에 실패했습니다.");
                                }
                            };
                        }
                    }
                }
            }
        });

        // 수정 화면 진입 시 기존 저장된 HTML(Summernote 포함) 복원
        const initialHtml = contentEl.value;
        if (initialHtml && initialHtml.trim().length > 0) {
            quill.clipboard.dangerouslyPasteHTML(initialHtml);
        }

        // 클립보드 이미지 붙여넣기 시에도 원본 대용량 삽입 대신 자동 압축 적용
        quill.root.addEventListener("paste", async (e) => {
            const items = e.clipboardData && e.clipboardData.items;
            if (!items) {
                return;
            }
            for (const item of items) {
                if (item.type && item.type.startsWith("image/")) {
                    e.preventDefault();
                    const file = item.getAsFile();
                    if (!file) {
                        return;
                    }
                    try {
                        const dataUrl = await compressImageToDataUrl(file);
                        insertImageAtCursor(quill, dataUrl);
                    } catch (err) {
                        alert(err.message || "이미지 첨부에 실패했습니다.");
                    }
                    return;
                }
            }
        });

        window.cocomiEditor = {
            getHtml: function() {
                const html = quill.getSemanticHTML ? quill.getSemanticHTML() : quill.root.innerHTML;
                return html;
            },
            isEmpty: function() {
                const text = quill.getText().trim();
                const hasImage = quill.root.querySelector("img") !== null;
                return text.length === 0 && !hasImage;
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
