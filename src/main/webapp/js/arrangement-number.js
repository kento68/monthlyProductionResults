/**
 * 手配番号専用の登録・更新チェック。
 * 数値へ変換せず文字列で判定し、001234・000000も6桁として扱う。
 * 他項目の必須チェックや送信前補正より先に呼び出す。
 */
function validateArrangementNumberBeforeSubmit() {
    const input = document.getElementById('arrangementnumber');
    if (!/^\d{6}$/.test(input.value)) {
        alert('手配番号は6桁の数字で入力してください。');
        input.focus();
        return false;
    }
    return true;
}

// ------------------------------------------------------------
// 処理概要：手配番号の入力・貼り付け・IME確定時に半角数字だけを残す
// 目的　　：先頭0を保持し、他の数量・時間項目へ桁数制限を波及させない
// 注意点　：全角数字も変換せず除去する。入力途中の空欄・1～5桁は許可する。
// ------------------------------------------------------------
(function() {
    const input = document.getElementById('arrangementnumber');
    const form = input.form;
    let composing = false;

    function restrictInput() {
        const value = input.value;
        const caret = input.selectionStart;
        const filtered = value.replace(/[^0-9]/g, '').slice(0, 6);
        if (value !== filtered) {
            input.value = filtered;
            // 途中の文字を修正した場合も、カーソルが末尾へ飛ばないようにする。
            const position = value.slice(0, caret).replace(/[^0-9]/g, '').slice(0, 6).length;
            input.setSelectionRange(position, position);
        }
    }

    input.addEventListener('compositionstart', function() {
        composing = true;
    });
    input.addEventListener('input', function(event) {
        // IME変換を妨げず、確定した時点で全角文字を除去する。
        if (!composing && !event.isComposing) {
            restrictInput();
        }
    });
    input.addEventListener('compositionend', function() {
        composing = false;
        restrictInput();
    });
    input.addEventListener('change', restrictInput);

    input.addEventListener('paste', function(event) {
        if (!event.clipboardData) {
            return;
        }
        // maxlengthが貼り付け原文を切る前に不要文字を除去し、有効な先頭6桁を残す。
        event.preventDefault();
        const digits = event.clipboardData.getData('text').replace(/[^0-9]/g, '');
        const start = input.selectionStart;
        const end = input.selectionEnd;
        input.value = input.value.slice(0, start) + digits + input.value.slice(end);
        input.setSelectionRange(start + digits.length, start + digits.length);
        restrictInput();
        input.dispatchEvent(new Event('input', { bubbles: true }));
    });

    // EnterやrequestSubmitでも専用チェックを先行させ、既存の登録処理へ一本化する。
    // noValidateは自動表示だけを抑止し、既存のcheckValidityによる他項目の検証は維持する。
    form.noValidate = true;
    form.addEventListener('submit', function(event) {
        event.preventDefault();
        event.stopImmediatePropagation();
        submitForm();
    }, true);
})();
