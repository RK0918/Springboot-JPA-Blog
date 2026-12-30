(function() {
    function syncHeaderMsgBadge(count) {
        const num = Number(count) || 0;
        const label = num > 99 ? "99+" : String(num);
        if (num > 0) {
            $("#dm-tab-unread, #cocomi-msg-badge").text(label).removeClass("d-none");
        } else {
            $("#dm-tab-unread, #cocomi-msg-badge").addClass("d-none").text("");
        }
    }

    // 1) /messages : 유저별 묶음 대화 목록 + 새 쪽지 쓰기
    const inboxApp = {
        currentTab: "threads",
        pollTimer: null,

        init: function() {
            const $app = $("#dm-app");
            if ($app.length === 0) {
                return;
            }

            const initialTab = $app.attr("data-initial-tab") || "threads";
            const initialTo = ($app.attr("data-initial-to") || "").trim();
            if (initialTo) {
                $("#dm-receiver").val(initialTo);
            }

            $("[data-dm-tab]").on("click", (e) => {
                e.preventDefault();
                this.switchTab($(e.currentTarget).attr("data-dm-tab"));
            });

            $("#btn-dm-go-compose").on("click", () => {
                this.switchTab("compose");
                $("#dm-receiver").focus();
            });

            $("#dm-content").on("input", () => {
                $("#dm-char-count").text(($("#dm-content").val() || "").length);
            });

            $("#btn-dm-send").on("click", () => this.sendNewMessage());

            this.switchTab(initialTab);
            // 대화 목록이 열려 있고 탭이 활성 상태일 때 5초마다 새 쪽지 자동 갱신
            this.pollTimer = setInterval(() => {
                if (!document.hidden && this.currentTab === "threads") {
                    this.loadThreads();
                }
            }, 5000);
        },

        switchTab: function(tab) {
            this.currentTab = tab;
            $("[data-dm-tab]").removeClass("active");
            $("#tab-dm-" + tab).addClass("active");
            $("#dm-pane-threads, #dm-pane-compose").addClass("d-none");
            $("#dm-pane-" + tab).removeClass("d-none");

            if (tab === "threads") {
                this.loadThreads();
            }
        },

        loadThreads: function() {
            $.ajax({
                type: "GET",
                url: "/api/messages/threads",
                dataType: "json"
            }).done((resp) => {
                if (!resp || !resp.data) {
                    return;
                }
                syncHeaderMsgBadge(resp.data.unreadCount);
                this.renderThreads(resp.data.threads || []);
            });
        },

        renderThreads: function(threads) {
            const $list = $("#dm-thread-list").empty();
            const $empty = $("#dm-threads-empty");

            if (!threads || threads.length === 0) {
                $empty.removeClass("d-none");
                return;
            }
            $empty.addClass("d-none");

            threads.forEach((t) => {
                const $row = $("<a>")
                    .attr("href", "/messages/thread/" + t.peerId)
                    .addClass("dm-thread-row" + (t.unreadCount > 0 ? " is-unread" : ""));

                const $left = $("<div>").addClass("dm-thread-peer");
                $("<div>")
                    .addClass("dm-thread-peer-name" + (t.withdrawn ? " withdrawn-user" : ""))
                    .text(t.peerName || "탈퇴한 유저")
                    .appendTo($left);
                $("<div>")
                    .addClass("dm-thread-date")
                    .text(t.lastDate || "")
                    .appendTo($left);

                const $mid = $("<div>").addClass("dm-thread-body");
                $("<span>").addClass("dm-thread-preview").text(t.lastContent || "").appendTo($mid);

                const $counts = $("<div>").addClass("dm-thread-counts");
                if (t.unreadCount > 0) {
                    $("<span>")
                        .addClass("dm-thread-unread-num")
                        .attr("title", "읽지 않은 쪽지")
                        .text("NEW " + t.unreadCount)
                        .appendTo($counts);
                }
                $("<span>")
                    .addClass("dm-thread-total-num")
                    .attr("title", "주고받은 전체 쪽지 수")
                    .text(String(t.totalCount || 0))
                    .appendTo($counts);

                $row.append($left, $mid, $counts);
                $list.append($row);
            });
        },

        sendNewMessage: function() {
            const receiverNickname = ($("#dm-receiver").val() || "").trim();
            const content = ($("#dm-content").val() || "").trim();

            if (!receiverNickname) {
                alert("받는 사람의 닉네임을 입력해주세요.");
                $("#dm-receiver").focus();
                return;
            }
            if (!content) {
                alert("쪽지 내용을 입력해주세요.");
                $("#dm-content").focus();
                return;
            }
            if (content.length > 500) {
                alert("쪽지는 최대 500자까지 입력할 수 있습니다.");
                return;
            }

            const $btn = $("#btn-dm-send");
            $btn.prop("disabled", true).text("전송 중...");

            $.ajax({
                type: "POST",
                url: "/api/messages",
                data: JSON.stringify({ receiverNickname: receiverNickname, content: content }),
                contentType: "application/json; charset=utf-8",
                dataType: "json"
            }).done((resp) => {
                const receiverId = resp && resp.data ? resp.data.receiverId : null;
                if (receiverId) {
                    location.href = "/messages/thread/" + receiverId;
                } else {
                    location.href = "/messages";
                }
            }).fail((xhr) => {
                const msg = (xhr.responseJSON && xhr.responseJSON.data) ? xhr.responseJSON.data : "쪽지 발송에 실패했습니다.";
                alert(msg);
            }).always(() => {
                $btn.prop("disabled", false).text("구름메시지 보내기");
            });
        }
    };

    // 2) /messages/thread/{peerId} : 실시간 증분 동기화 구름메시지 대화방
    const threadApp = {
        peerId: 0,
        canSend: false,
        lastId: 0,
        lastDateKey: "",
        renderedIds: new Set(),
        polling: false,
        pollTimer: null,

        init: function() {
            const $app = $("#dm-thread-app");
            if ($app.length === 0) {
                return;
            }

            this.peerId = Number($app.attr("data-peer-id")) || 0;
            this.canSend = $app.attr("data-can-send") === "true";

            $("#cloud-chat-input").on("input", () => {
                $("#cloud-chat-char-count").text(($("#cloud-chat-input").val() || "").length);
            });

            // Enter로 바로 전송, Shift+Enter는 줄바꿈 (한글 조합 중 전송 방지)
            $("#cloud-chat-input").on("keydown", (e) => {
                if (e.key === "Enter" && !e.shiftKey && !e.isComposing) {
                    e.preventDefault();
                    this.send();
                }
            });

            $("#btn-cloud-chat-send").on("click", () => this.send());

            this.fetchDelta(true);
            // 2.5초 간격 증분 폴링(afterId)으로 근실시간 송수신 및 읽음 상태 동기화
            this.pollTimer = setInterval(() => {
                if (!document.hidden) {
                    this.fetchDelta(false);
                }
            }, 2500);

            document.addEventListener("visibilitychange", () => {
                if (!document.hidden) {
                    this.fetchDelta(false);
                }
            });
        },

        isNearBottom: function($box) {
            const el = $box.get(0);
            if (!el) {
                return true;
            }
            return el.scrollHeight - el.scrollTop - el.clientHeight < 90;
        },

        scrollToBottom: function($box) {
            const el = $box.get(0);
            if (el) {
                el.scrollTop = el.scrollHeight;
            }
        },

        fetchDelta: function(isInitial) {
            if (this.polling) {
                return;
            }
            this.polling = true;

            $.ajax({
                type: "GET",
                url: "/api/messages/thread/" + this.peerId,
                data: { afterId: this.lastId },
                dataType: "json"
            }).done((resp) => {
                if (!resp || !resp.data) {
                    return;
                }
                const data = resp.data;
                syncHeaderMsgBadge(data.unreadCount);

                const messages = data.messages || [];
                if (messages.length > 0) {
                    this.appendMessages(messages, isInitial, true);
                } else if (isInitial && this.renderedIds.size === 0) {
                    $("#cloud-chat-empty").removeClass("d-none");
                }

                this.syncReadReceipts(data.lastReadSentId || 0);
                $("#cloud-chat-sync-status").text("실시간 동기화 중").removeClass("is-offline");
            }).fail(() => {
                $("#cloud-chat-sync-status").text("연결 재시도 중...").addClass("is-offline");
            }).always(() => {
                this.polling = false;
            });
        },

        syncDateDividers: function($box) {
            $box.find(".cloud-chat-date-divider").remove();
            let prevDateKey = "";
            $box.find(".cloud-chat-row").each(function() {
                const dateKey = $(this).attr("data-date-key") || "";
                if (dateKey && dateKey !== prevDateKey) {
                    prevDateKey = dateKey;
                    $("<div>")
                        .addClass("cloud-chat-date-divider")
                        .text(dateKey)
                        .insertBefore($(this));
                }
            });
            this.lastDateKey = prevDateKey;
        },

        appendMessages: function(messages, forceScroll, advanceCursor) {
            const $box = $("#cloud-chat-messages");
            const shouldScroll = forceScroll || this.isNearBottom($box);
            let insertedAny = false;

            messages.forEach((msg) => {
                // 서버 조회 응답으로 확정된 경우에만 폴링 커서(lastId)를 전진시켜 동시 송수신 시 상대 메시지 누락 방지
                if (advanceCursor && msg.id > this.lastId) {
                    this.lastId = msg.id;
                }
                if (this.renderedIds.has(msg.id)) {
                    return;
                }
                this.renderedIds.add(msg.id);
                insertedAny = true;

                const $row = $("<div>")
                    .addClass("cloud-chat-row " + (msg.mine ? "is-mine" : "is-peer"))
                    .attr("data-msg-id", msg.id)
                    .attr("data-date-key", msg.dateKey || "");

                const $meta = $("<div>").addClass("cloud-chat-sender-badge");
                $("<div>").addClass("cloud-chat-sender-name").text(msg.senderName || "탈퇴한 유저").appendTo($meta);

                const $bubbleWrap = $("<div>").addClass("cloud-chat-bubble-wrap");
                const $bubble = $("<div>").addClass("cloud-chat-bubble").text(msg.content || "");

                const $actions = $("<div>").addClass("cloud-chat-side-meta");
                const $delBtn = $("<button>")
                    .attr("type", "button")
                    .attr("title", "쪽지 삭제")
                    .attr("aria-label", "쪽지 삭제")
                    .addClass("cloud-chat-del-btn")
                    .text("×")
                    .on("click", () => this.deleteOne(msg.id, $row));
                $actions.append($delBtn);

                if (!msg.mine && typeof window.openReportModal === "function") {
                    $("<button>")
                        .attr("type", "button")
                        .attr("title", "이 쪽지 신고")
                        .attr("aria-label", "이 쪽지 신고")
                        .addClass("cloud-chat-report-btn")
                        .text("신고")
                        .on("click", () => window.openReportModal("MESSAGE", msg.id, "받은 구름메시지"))
                        .appendTo($actions);
                }

                if (msg.mine) {
                    $("<span>")
                        .addClass("cloud-chat-read-flag" + (msg.checked ? " is-read" : ""))
                        .attr("data-sent-id", msg.id)
                        .text(msg.checked ? "읽음" : "안읽음")
                        .appendTo($actions);
                }

                // PC·모바일 모두 발신/수신 말풍선 옆에 시각이 항상 표시되도록 side-meta에 배치
                $("<span>")
                    .addClass("cloud-chat-bubble-time")
                    .text(msg.timeLabel || msg.createDate || "")
                    .appendTo($actions);

                if (msg.mine) {
                    $bubbleWrap.append($actions, $bubble);
                    $row.append($bubbleWrap, $meta);
                } else {
                    $bubbleWrap.append($bubble, $actions);
                    $row.append($meta, $bubbleWrap);
                }

                // 늦게 도착한 상대 메시지도 ID 오름차순 위치에 정확히 삽입
                let $insertBefore = null;
                $box.find(".cloud-chat-row").each(function() {
                    const existingId = Number($(this).attr("data-msg-id")) || 0;
                    if (existingId > msg.id) {
                        $insertBefore = $(this);
                        return false;
                    }
                });
                if ($insertBefore) {
                    $row.insertBefore($insertBefore);
                } else {
                    $box.append($row);
                }
            });

            if (insertedAny) {
                $("#cloud-chat-empty").addClass("d-none");
                this.syncDateDividers($box);
                if (shouldScroll) {
                    this.scrollToBottom($box);
                }
            }
        },

        syncReadReceipts: function(lastReadSentId) {
            if (!lastReadSentId) {
                return;
            }
            $("#cloud-chat-messages .cloud-chat-read-flag").each(function() {
                const sentId = Number($(this).attr("data-sent-id")) || 0;
                if (sentId > 0 && sentId <= lastReadSentId) {
                    $(this).addClass("is-read").text("읽음");
                }
            });
        },

        send: function() {
            if (!this.canSend) {
                return;
            }
            const $input = $("#cloud-chat-input");
            const content = ($input.val() || "").trim();
            if (!content) {
                $input.focus();
                return;
            }
            if (content.length > 500) {
                alert("쪽지는 최대 500자까지 입력할 수 있습니다.");
                return;
            }

            const $btn = $("#btn-cloud-chat-send");
            $btn.prop("disabled", true);

            $.ajax({
                type: "POST",
                url: "/api/messages/thread/" + this.peerId,
                data: JSON.stringify({ content: content }),
                contentType: "application/json; charset=utf-8",
                dataType: "json"
            }).done((resp) => {
                $input.val("");
                $("#cloud-chat-char-count").text("0");
                if (resp && resp.data) {
                    // 발신 응답은 즉시 렌더링만 하고 폴링 커서(lastId)는 건드리지 않음
                    this.appendMessages([resp.data], true, false);
                }
                $input.focus();
            }).fail((xhr) => {
                const msg = (xhr.responseJSON && xhr.responseJSON.data) ? xhr.responseJSON.data : "메시지 전송에 실패했습니다.";
                alert(msg);
            }).always(() => {
                $btn.prop("disabled", false);
            });
        },

        deleteOne: function(messageId, $row) {
            if (!confirm("이 쪽지를 삭제하시겠습니까?")) {
                return;
            }
            $.ajax({
                type: "DELETE",
                url: "/api/messages/" + messageId,
                dataType: "json"
            }).done(() => {
                const $box = $("#cloud-chat-messages");
                $row.remove();
                this.renderedIds.delete(messageId);
                this.syncDateDividers($box);
                if ($box.find(".cloud-chat-row").length === 0) {
                    $("#cloud-chat-empty").removeClass("d-none");
                }
            }).fail((xhr) => {
                const msg = (xhr.responseJSON && xhr.responseJSON.data) ? xhr.responseJSON.data : "쪽지 삭제에 실패했습니다.";
                alert(msg);
            });
        }
    };

    $(document).ready(() => {
        inboxApp.init();
        threadApp.init();
    });
})();
