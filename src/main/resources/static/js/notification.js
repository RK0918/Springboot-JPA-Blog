// 로그인 상태일 때 헤더 구름 알림종(미읽음 댓글·추천 10개 돌파 알림) 로드 및 읽음 처리
(function() {
    function initNotificationBell() {
        const $wrap = $("#cocomi-noti-wrap");
        if ($wrap.length === 0) {
            return;
        }

        const $btn = $("#cocomi-noti-btn");
        const $badge = $("#cocomi-noti-badge");
        const $dropdown = $("#cocomi-noti-dropdown");
        const $list = $("#cocomi-noti-list");
        const $readAllBtn = $("#cocomi-noti-read-all");

        let currentItems = [];

        function render(items) {
            currentItems = items || [];
            const count = currentItems.length;
            if (count > 0) {
                $badge.text(count > 9 ? "9+" : String(count)).removeClass("d-none");
                $readAllBtn.removeClass("d-none");
            } else {
                $badge.addClass("d-none").text("");
                $readAllBtn.addClass("d-none");
            }

            $list.empty();
            if (count === 0) {
                $("<div>")
                    .addClass("cocomi-noti-empty")
                    .text("새로운 알림이 없습니다.")
                    .appendTo($list);
                return;
            }

            currentItems.forEach((item) => {
                const $row = $("<button>")
                    .attr("type", "button")
                    .addClass("cocomi-noti-item");

                const isPopular = item.type === "POPULAR_10";
                const $top = $("<div>").addClass("cocomi-noti-item-top");
                $("<span>")
                    .addClass("cocomi-noti-tag " + (isPopular ? "is-popular" : "is-reply"))
                    .text(isPopular ? "추천 10+" : "댓글")
                    .appendTo($top);
                $("<span>")
                    .addClass("cocomi-noti-time")
                    .text(item.createDate || "")
                    .appendTo($top);

                const $msg = $("<div>")
                    .addClass("cocomi-noti-msg")
                    .text(item.message || "");

                $row.append($top, $msg);
                $row.on("click", function() {
                    // 클릭 즉시 읽음 처리(배지·목록 제거) 후 해당 게시글로 이동
                    $.ajax({
                        type: "POST",
                        url: `/api/notifications/${item.id}/read`,
                        dataType: "json"
                    }).always(function() {
                        location.href = `/board/${item.boardId}`;
                    });
                });

                $list.append($row);
            });
        }

        function fetchNotifications() {
            $.ajax({
                type: "GET",
                url: "/api/notifications",
                dataType: "json"
            }).done(function(resp) {
                if (resp && resp.status === 200 && Array.isArray(resp.data)) {
                    render(resp.data);
                }
            });
        }

        $btn.on("click", function(e) {
            e.stopPropagation();
            const isOpen = !$dropdown.hasClass("d-none");
            if (isOpen) {
                $dropdown.addClass("d-none");
                $btn.attr("aria-expanded", "false");
            } else {
                $dropdown.removeClass("d-none");
                $btn.attr("aria-expanded", "true");
                fetchNotifications();
            }
        });

        $readAllBtn.on("click", function(e) {
            e.stopPropagation();
            $.ajax({
                type: "POST",
                url: "/api/notifications/read-all",
                dataType: "json"
            }).done(function() {
                render([]);
            });
        });

        $(document).on("click", function(e) {
            if (!$(e.target).closest("#cocomi-noti-wrap").length) {
                $dropdown.addClass("d-none");
                $btn.attr("aria-expanded", "false");
            }
        });

        $(document).on("keydown", function(e) {
            if (e.key === "Escape" && !$dropdown.hasClass("d-none")) {
                $dropdown.addClass("d-none");
                $btn.attr("aria-expanded", "false").focus();
            }
        });

        function fetchUnreadMessageCount() {
            const $msgBadge = $("#cocomi-msg-badge");
            if ($msgBadge.length === 0) {
                return;
            }
            $.ajax({
                type: "GET",
                url: "/api/messages/unread-count",
                dataType: "json"
            }).done(function(resp) {
                const count = (resp && resp.status === 200) ? Number(resp.data) : 0;
                if (count > 0) {
                    $msgBadge.text(count > 99 ? "99+" : String(count)).removeClass("d-none");
                } else {
                    $msgBadge.addClass("d-none").text("");
                }
            });
        }

        fetchNotifications();
        fetchUnreadMessageCount();
    }

    $(document).ready(initNotificationBell);
})();
