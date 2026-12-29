let index = {
    init: function() {
        $("#btn-save").on("click", ()=> {
            this.save();
        });

        $("#btn-delete").on("click", ()=> {
            this.deleteById();

        });
        $("#btn-update").on("click", ()=> {
            this.update();

        });

        $("#btn-reply-save").on("click", ()=> {
            this.replySave();
        });

        // 댓글 입력창에서 Enter로 바로 등록 (Shift+Enter는 줄바꿈, 한글 조합 중 중복 전송 방지)
        $("#reply-content").on("keydown", (e) => {
            if (e.key === "Enter" && !e.shiftKey && !e.isComposing) {
                e.preventDefault();
                this.replySave();
            }
        });

        $("#btn-board-like").on("click", ()=> {
            this.toggleLike();
        });

    },


    save: function() {
        let categoryId = $("#categoryId").val();
        if (!categoryId) {
            alert("카테고리를 선택해주세요.");
            return;
        }
        let title = ($("#title").val() || "").trim();
        if (!title) {
            alert("제목을 입력해주세요.");
            return;
        }
        if (window.cocomiEditor) {
            if (window.cocomiEditor.isUploading && window.cocomiEditor.isUploading()) {
                alert("미디어 업로드가 완료될 때까지 잠시 기다려주세요.");
                return;
            }
            if (window.cocomiEditor.isEmpty()) {
                alert("내용을 입력해주세요.");
                return;
            }
            window.cocomiEditor.syncToInput();
        }
        let data = {
            title : title,
            content : $("#content").val(),
            category : { id : Number(categoryId) },
            noticeType : $("#noticeType").length ? $("#noticeType").val() : null
        };

        $.ajax({
            type : "POST",
            url : "/api/board",
            data : JSON.stringify(data),
            contentType : "application/json; charset=utf-8",
            dataType : "json"
        }).done(function(resp){
            if (window.cocomiEditor && window.cocomiEditor.markClean) {
                window.cocomiEditor.markClean();
            }
            alert("글쓰기 완료");
            location.href = "/board/category/" + categoryId;
        }).fail(function(xhr){
            let msg = (xhr.responseJSON && xhr.responseJSON.data)
                ? xhr.responseJSON.data
                : "글쓰기에 실패했습니다.";
            alert(msg);
        });
    },

    deleteById: function() {
            if (!confirm("게시글을 삭제하시겠습니까?")) {
                return;
            }
            let id = $("#id").text();
            // delete를 위해선 id값이 필요하고 이를 변수에 할당하여 아래
            // url -> /api/board/ + id 로 함


            $.ajax({
                type : "DELETE", // data(title, content)를 보낸다
                url : "/api/board/" + id, // 이 주소로
                /** save와 달리 data와 contentType이 필요없음 삭제만 할거니*/
                dataType : "json" // 요청을 서버로 해서 응답이 왔을 때 기본적으로 모든 것이 문자열( 생긴게 json이면 =>
            }).done(function(resp){
                alert("글삭제 완료");
                // 삭제된 게시글 URL이 뒤로가기 히스토리에 남지 않도록 replace 사용
                location.replace("/");
            }).fail(function(error){
                alert(JSON.stringify(error));
            });

        },

        update: function() {
                let id = $("#id").val();
                let categoryId = $("#categoryId").val();
                let title = ($("#title").val() || "").trim();
                if (!title) {
                    alert("제목을 입력해주세요.");
                    return;
                }
                if (window.cocomiEditor) {
                    if (window.cocomiEditor.isUploading && window.cocomiEditor.isUploading()) {
                        alert("미디어 업로드가 완료될 때까지 잠시 기다려주세요.");
                        return;
                    }
                    if (window.cocomiEditor.isEmpty()) {
                        alert("내용을 입력해주세요.");
                        return;
                    }
                    window.cocomiEditor.syncToInput();
                }

                let data = {
                    title : title,
                    content : $("#content").val(),
                    category : categoryId ? { id : Number(categoryId) } : null,
                    noticeType : $("#noticeType").length ? $("#noticeType").val() : null
                };

                $.ajax({
                    type : "PUT",
                    url : "/api/board/" + id,
                    data : JSON.stringify(data),
                    contentType : "application/json; charset=utf-8",
                    dataType : "json"
                }).done(function(resp){
                    if (window.cocomiEditor && window.cocomiEditor.markClean) {
                        window.cocomiEditor.markClean();
                    }
                    alert("글수정 완료");
                    location.href = "/board/" + id;
                }).fail(function(xhr){
                    let msg = (xhr.responseJSON && xhr.responseJSON.data)
                        ? xhr.responseJSON.data
                        : "글수정에 실패했습니다.";
                    alert(msg);
                });
            },


            // 이 댓글이 어디에 달렸는지 알아야됨 .
            replySave: function() {
                    let $btn = $("#btn-reply-save");
                    if ($btn.prop("disabled")) {
                        return;
                    }
                    let content = ($("#reply-content").val() || "").trim();
                    if (!content) {
                        alert("댓글 내용을 입력해주세요.");
                        $("#reply-content").focus();
                        return;
                    }
                    let data = {
                        userId : $("#userId").val(),
                        boardId : $("#boardId").val(),
                        content: content
                    };

                    $btn.prop("disabled", true);
                    $.ajax({
                        type : "POST",
                        url : `/api/board/${data.boardId}/reply`,
                        data : JSON.stringify(data),
                        contentType : "application/json; charset=utf-8",
                        dataType : "json"
                    }).done(function(resp){
                        location.href = `/board/${data.boardId}`;
                    }).fail(function(xhr){
                        let msg = (xhr.responseJSON && xhr.responseJSON.data)
                            ? xhr.responseJSON.data
                            : "댓글 작성에 실패했습니다.";
                        alert(msg);
                        $btn.prop("disabled", false);
                    });

                },


            replyDelete: function(boardId, replyId) {
                                if (!confirm("댓글을 삭제하시겠습니까?")) {
                                    return;
                                }
                                $.ajax({
                                    type : "DELETE", // data(title, content)를 보낸다
                                    url : `/api/board/${boardId}/reply/${replyId}`, // 이 주소로(주소 없으면 BoardApicontroller에서 만들어줌) -> 없으므로 만들어줘야됨 .
                                    // data랑 contentype은 필요없음. delete이기 때문.
                                    dataType : "json"
                                }).done(function(resp){
                                    alert("댓글 삭제 성공");
                                    location.href = `/board/${boardId}`;
                                }).fail(function(error){
                                    alert(JSON.stringify(error));
                                }); // ajax통신을 통해서 3개의 ㅍ ㅏ라미터를 데이터를 json 변경하고 insert 요청

                            },

            toggleLike: function() {
                let $btn = $("#btn-board-like");
                if (String($btn.data("logged-in")) !== "true") {
                    if (confirm("로그인 후 추천할 수 있습니다. 로그인 페이지로 이동할까요?")) {
                        location.href = "/auth/loginForm";
                    }
                    return;
                }

                let boardId = $btn.data("board-id");
                $btn.prop("disabled", true);

                $.ajax({
                    type: "POST",
                    url: `/api/board/${boardId}/like`,
                    dataType: "json"
                }).done(function(resp) {
                    if (resp && resp.status === 200 && resp.data) {
                        $("#board-like-count, #detail-header-like-count").text(resp.data.likeCount);
                        $btn.toggleClass("is-liked", Boolean(resp.data.liked));
                    } else {
                        alert((resp && resp.data) ? resp.data : "추천 처리에 실패했습니다.");
                    }
                }).fail(function(xhr) {
                    let msg = (xhr.responseJSON && xhr.responseJSON.data)
                        ? xhr.responseJSON.data
                        : "추천 처리에 실패했습니다.";
                    alert(msg);
                }).always(function() {
                    $btn.prop("disabled", false);
                });
            },





   }

index.init(); // 저기 위 let index = {} 은 오브젝트라 호출해줘야됨.