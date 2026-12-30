(function () {
    const MAX_DETAIL_LEN = 300;

    function updateDetailCounter() {
        const len = ($("#report-detail").val() || "").length;
        $("#report-detail-count").text(len);
    }

    window.openReportModal = function (targetType, targetId, targetLabel) {
        const $modal = $("#cocomi-report-modal");
        if ($modal.length === 0) {
            return;
        }
        $("#report-target-type").val(targetType);
        $("#report-target-id").val(targetId);
        $("#report-modal-subtitle").text("신고 대상: " + (targetLabel || "콘텐츠"));
        $("#report-reason").val("SPAM");
        $("#report-detail").val("");
        updateDetailCounter();
        $("#btn-report-submit").prop("disabled", false).text("신고 접수");
        $modal.modal("show");
    };

    $(document).ready(function () {
        if ($("#cocomi-report-modal").length === 0) {
            return;
        }

        $("#report-detail").on("input", updateDetailCounter);

        $("#btn-report-submit").on("click", function () {
            const $btn = $(this);
            if ($btn.prop("disabled")) {
                return;
            }
            const targetType = $("#report-target-type").val();
            const targetId = Number($("#report-target-id").val());
            const reason = $("#report-reason").val();
            const detail = ($("#report-detail").val() || "").trim();

            if (!reason) {
                alert("신고 사유를 선택해주세요.");
                return;
            }
            if (reason === "ETC" && !detail) {
                alert("기타 사유를 선택한 경우 상세 내용을 입력해주세요.");
                $("#report-detail").focus();
                return;
            }
            if (detail.length > MAX_DETAIL_LEN) {
                alert("상세 사유는 최대 " + MAX_DETAIL_LEN + "자까지 입력할 수 있습니다.");
                return;
            }

            $btn.prop("disabled", true).text("접수 중...");
            $.ajax({
                type: "POST",
                url: "/api/reports",
                data: JSON.stringify({
                    targetType: targetType,
                    targetId: targetId,
                    reason: reason,
                    detail: detail
                }),
                contentType: "application/json; charset=utf-8",
                dataType: "json"
            }).done(function (resp) {
                $("#cocomi-report-modal").modal("hide");
                alert((resp && resp.data) ? resp.data : "신고가 접수되었습니다.");
            }).fail(function (xhr) {
                const msg = (xhr.responseJSON && xhr.responseJSON.data)
                    ? xhr.responseJSON.data
                    : "신고 접수에 실패했습니다.";
                alert(msg);
            }).always(function () {
                $btn.prop("disabled", false).text("신고 접수");
            });
        });
    });
})();
