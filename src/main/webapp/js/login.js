/* ログイン専用。画面とサーバーの両方でID・PINの正規化と検証を行う。 */
(() => {
    'use strict';
    const form = document.getElementById('loginForm');
    const user = document.getElementById('user');
    const pin = document.getElementById('pass');
    // 全角英数字・記号・空白を半角化する。PINを数値型にせず先頭の0を保持する。
    const normalize = value => value.replace(/\u3000/g, ' ')
        .replace(/[！-～]/g, c => String.fromCharCode(c.charCodeAt(0) - 0xFEE0)).trim().replace(/ +/g, ' ');
    // 共通ユーザーへの切替時は前のユーザーのPINを残さない。
    function updateUser() {
        const common = user.value === '共通ユーザー';
        pin.value = '';
        pin.disabled = common;
        pin.required = !common;
        pin.placeholder = common ? '共通ユーザーはPIN不要' : 'PIN（数字4桁以内）';
    }
    user.addEventListener('change', updateUser);
    updateUser();
    form.addEventListener('submit', event => {
        pin.value = normalize(pin.value);
        if (!user.value || (user.value !== '共通ユーザー' &&
                (!/^[A-Za-z0-9]{1,10}$/.test(normalize(user.value)) || !/^[0-9]{1,4}$/.test(pin.value)))) {
            event.preventDefault();
            alert('ユーザーを選択し、PINを数字4桁以内で入力してください。');
            if (!pin.disabled) pin.focus();
        }
    });
})();
