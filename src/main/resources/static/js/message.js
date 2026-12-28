(function() {
    const dmApp = {
        currentTab: "received",
        receivedPage: 0,
        sentPage: 0,
        activeMessage: null,

        init: function() {
            const $app = $("#dm-app");
            if ($app.length === 0) {
                return;
            }

            const initialTab = $app.attr("data-initial-tab") || "received";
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

            $("#btn-dm-send").on("click", () => this.sendMessage());
            $("#btn-dm-modal-delete").on("click", () => this.deleteActiveMessage());
            $("#btn-dm-modal-reply").on("click", () => this.replyToActiveMessage());

            this.switchTab(initialTab);
        },

        switchTab: function(tab) {
            this.currentTab = tab;
            $("[data-dm-tab]").removeClass("active");
            $("#tab-dm-" + tab).addClass("active");
            $("#dm-pane-received, #dm-pane-sent, #dm-pane-compose").addClass("d-none");
            $("#dm-pane-" + tab).removeClass("d-none");

            if (tab === "received") {
                this.loadReceived(this.receivedPage);
            } else if (tab === "sent") {
                this.loadSent(this.sentPage);
            }
        },

        updateUnreadBadges: function(count) {
            const num = Number(count) || 0;
            const label = num > 99 ? "99+" : String(num);
            if (num > 0) {
                $("#dm-tab-unread, #cocomi-msg-badge").text(label).removeClass("d-none");
            } else {
                $("#dm-tab-unread, #cocomi-msg-badge").addClass("d-none").text("");
            }
        },

        loadReceived: function(page) {
            this.receivedPage = page;
            $.ajax({
                type: "GET",
                url: "/api/messages/received",
                data: { page: page, size: 15 },
                dataType: "json"
            }).done((resp) => {
                if (!resp || !resp.data) {
                    return;
                }
                const data = resp.data;
                this.updateUnreadBadges(data.unreadCount);
                this.renderList("received", data.items || [], data.page, data.totalPages);
            });
        },

        loadSent: function(page) {
            this.sentPage = page;
            $.ajax({
                type: "GET",
                url: "/api/messages/sent",
                data: { page: page, size: 15 },
                dataType: "json"
            }).done((resp) => {
                if (!resp || !resp.data) {
                    return;
                }
                const data = resp.data;
                this.renderList("sent", data.items || [], data.page, data.totalPages);
            });
        },

        renderList: function(box, items, currentPage, totalPages) {
            const $tbody = $("#dm-" + box + "-tbody").empty();
            const $empty = $("#dm-" + box + "-empty");
            const $pager = $("#dm-" + box + "-pagination").empty();

            if (!items || items.length === 0) {
                $empty.removeClass("d-none");
                $pager.addClass("d-none");
                return;
            }
            $empty.addClass("d-none");

            items.forEach((item) => {
                const isReceived = box === "received";
                const peerName = isReceived ? item.senderName : item.receiverName;
                const $tr = $("<tr>").addClass("dm-row");
                if (isReceived && !item.checked) {
                    $tr.addClass("dm-row-unread");
                }

                $("<td>").addClass("font-weight-bold text-truncate").css("max-width", "150px")
                    .text(peerName || "탈퇴한 유저").appendTo($tr);
                $("<td>").append(
                    $("<div>").addClass("dm-content-preview").text(item.content || "")
                ).appendTo($tr);
                $("<td>").addClass("text-center text-muted small").text(item.createDate || "").appendTo($tr);

                const $badge = $("<span>").addClass("badge " + (item.checked ? "badge-light border text-muted" : "badge-primary"))
                    .text(item.checked ? "읽음" : (isReceived ? "새 쪽지" : "미열람"));
                $("<td>").addClass("text-center").append($badge).appendTo($tr);

                $tr.on("click", () => this.openMessage(item.id, box));
                $tbody.append($tr);
            });

            if (totalPages > 1) {
                $pager.removeClass("d-none");
                const $ul = $("<ul>").addClass("pagination pagination-sm mb-0");
                for (let i = 0; i < totalPages; i++) {
                    const $li = $("<li>").addClass("page-item" + (i === currentPage ? " active" : ""));
                    $("<button>").attr("type", "button").addClass("page-link").text(String(i + 1))
                        .on("click", () => (box === "received" ? this.loadReceived(i) : this.loadSent(i)))
                        .appendTo($li);
                    $ul.append($li);
                }
                $pager.append($ul);
            } else {
                $pager.addClass("d-none");
            }
        },

        openMessage: function(messageId, box) {
            $.ajax({
                type: "GET",
                url: "/api/messages/" + messageId,
                dataType: "json"
            }).done((resp) => {
                if (!resp || !resp.data) {
                    return;
                }
                const msg = resp.data;
                this.activeMessage = { data: msg, box: box };
                const isReceived = box === "received";

                $("#dm-modal-peer-label").text(isReceived ? "보낸 사람" : "받는 사람");
                $("#dm-modal-peer").text(isReceived ? msg.senderName : msg.receiverName);
                $("#dm-modal-date").text(msg.createDate || "");
                $("#dm-modal-content").text(msg.content || "");

                if (msg.canReply) {
                    $("#btn-dm-modal-reply").removeClass("d-none");
                } else {
                    $("#btn-dm-modal-reply").addClass("d-none");
                }

                $("#dmDetailModal").modal("show");
                if (isReceived) {
                    this.loadReceived(this.receivedPage);
                }
            }).fail((xhr) => {
                const msg = (xhr.responseJSON && xhr.responseJSON.data) ? xhr.responseJSON.data : "쪽지를 불러올 수 없습니다.";
                alert(msg);
            });
        },

        replyToActiveMessage: function() {
            if (!this.activeMessage || !this.activeMessage.data || !this.activeMessage.data.canReply) {
                return;
            }
            const senderName = this.activeMessage.data.senderName;
            $("#dmDetailModal").modal("hide");
            $("#dm-receiver").val(senderName);
            $("#dm-content").val("");
            $("#dm-char-count").text("0");
            this.switchTab("compose");
            $("#dm-content").focus();
        },

        deleteActiveMessage: function() {
            if (!this.activeMessage || !this.activeMessage.data) {
                return;
            }
            if (!confirm("쪽지를 삭제하시겠습니까?")) {
                return;
            }
            const targetId = this.activeMessage.data.id;
            const box = this.activeMessage.box;

            $.ajax({
                type: "DELETE",
                url: "/api/messages/" + targetId,
                dataType: "json"
            }).done(() => {
                $("#dmDetailModal").modal("hide");
                this.activeMessage = null;
                if (box === "received") {
                    this.loadReceived(this.receivedPage);
                } else {
                    this.loadSent(this.sentPage);
                }
            }).fail((xhr) => {
                const msg = (xhr.responseJSON && xhr.responseJSON.data) ? xhr.responseJSON.data : "쪽지 삭제에 실패했습니다.";
                alert(msg);
            });
        },

        sendMessage: function() {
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
            if (content.length > 1000) {
                alert("쪽지는 최대 1,000자까지 입력할 수 있습니다.");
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
            }).done(() => {
                alert("쪽지를 보냈습니다.");
                $("#dm-receiver").val("");
                $("#dm-content").val("");
                $("#dm-char-count").text("0");
                this.sentPage = 0;
                this.switchTab("sent");
            }).fail((xhr) => {
                const msg = (xhr.responseJSON && xhr.responseJSON.data) ? xhr.responseJSON.data : "쪽지 발송에 실패했습니다.";
                alert(msg);
            }).always(() => {
                $btn.prop("disabled", false).text("쪽지 보내기");
            });
        }
    };

    $(document).ready(() => dmApp.init());
})();
