const paymentForm = document.querySelector('[data-payment-form]');

if (paymentForm) {
    const method = paymentForm.querySelector('#declare-method');
    const amount = paymentForm.querySelector('#declare-amount');
    const fullAmount = paymentForm.querySelector('[data-full-amount]');
    const qrHint = paymentForm.querySelector('[data-qr-hint]');
    const declare = paymentForm.querySelector('[data-declare-submit]');

    function updatePaymentMethod() {
        const transfer = method.value === 'CHUYEN_KHOAN';
        qrHint.hidden = !transfer;
        if (transfer) {
            declare.setAttribute('formaction', declare.dataset.qrAction);
        } else {
            declare.removeAttribute('formaction');
        }
        declare.textContent = transfer ? 'Tạo mã QR' : 'Gửi';
    }

    fullAmount.hidden = false;
    fullAmount.addEventListener('click', () => {
        amount.value = amount.max;
        amount.focus();
    });
    method.addEventListener('change', updatePaymentMethod);
    updatePaymentMethod();
}

for (const button of document.querySelectorAll('[data-copy]')) {
    if (!navigator.clipboard) break;
    button.hidden = false;
    button.addEventListener('click', async () => {
        const element = document.getElementById(button.dataset.copy);
        const value = element.value !== undefined ? element.value : element.textContent;
        const status = document.getElementById('payment-copy-status');
        try {
            await navigator.clipboard.writeText(value);
            status.textContent = 'Đã sao chép.';
        } catch {
            status.textContent = 'Không thể sao chép tự động. Bạn có thể chọn và sao chép nội dung trên màn hình.';
        }
    });
}
