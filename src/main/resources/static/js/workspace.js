/* Presentation-only enhancement: no business form submissions, requests or persistent state. */
(() => {
    const sidebar = document.querySelector('.workspace .sidebar');
    if (!sidebar) return;
    document.body.classList.add('ui-enhanced');
    sidebar.id = 'workspace-sidebar';
    const title = document.querySelector('main h1');
    const breadcrumb = document.querySelector('[data-current-page]');
    if (title && breadcrumb) breadcrumb.textContent = title.textContent.trim();

    const toggle = document.querySelector('[data-sidebar-toggle]');
    const backdrop = document.createElement('button');
    backdrop.type = 'button';
    backdrop.className = 'sidebar-backdrop';
    backdrop.setAttribute('aria-label', 'Đóng menu điều hướng');
    backdrop.tabIndex = -1;
    document.body.append(backdrop);
    const mobile = window.matchMedia('(max-width: 63.99rem)');
    const setOpen = open => {
        document.body.classList.toggle('sidebar-open', open);
        sidebar.inert = mobile.matches && !open;
        if (toggle) {
            toggle.setAttribute('aria-expanded', String(open));
            toggle.setAttribute('aria-label', open ? 'Đóng menu điều hướng' : 'Mở menu điều hướng');
        }
    };
    if (toggle) {
        toggle.hidden = false;
        toggle.addEventListener('click', () => {
            const open = !document.body.classList.contains('sidebar-open');
            setOpen(open);
            if (open) sidebar.querySelector('a')?.focus();
        });
    }
    const close = () => { setOpen(false); toggle?.focus(); };
    backdrop.addEventListener('click', close);
    mobile.addEventListener('change', () => setOpen(false));
    setOpen(false);
    document.addEventListener('keydown', event => {
        if (event.key === 'Escape' && document.body.classList.contains('sidebar-open')) close();
        if (event.key === 'Tab' && mobile.matches && document.body.classList.contains('sidebar-open')) {
            const links = [...sidebar.querySelectorAll('a[href]')];
            const first = links[0], last = links[links.length - 1];
            if (event.shiftKey && document.activeElement === first) { event.preventDefault(); last?.focus(); }
            else if (!event.shiftKey && document.activeElement === last) { event.preventDefault(); first?.focus(); }
        }
    });

    const avatar = document.querySelector('[data-account-avatar]');
    const name = document.querySelector('.user-name')?.textContent.trim();
    if (avatar && name) {
        const words = name.split(/\s+/);
        avatar.textContent = (words[0][0] + (words.length > 1 ? words[words.length - 1][0] : '')).toLocaleUpperCase('vi');
    }
    document.querySelectorAll('.batch-picker').forEach(picker => {
        const summary = picker.querySelector('summary');
        picker.addEventListener('change', () => {
            const count = picker.querySelectorAll('input[name="dot"]:checked').length;
            summary.textContent = count ? count + ' đợt đã chọn' : 'Tất cả các đợt';
        });
        document.addEventListener('click', event => { if (!picker.contains(event.target)) picker.open = false; });
        document.addEventListener('keydown', event => { if (event.key === 'Escape') picker.open = false; });
    });
    document.querySelectorAll('[data-campaign-form]').forEach(form => {
        const choice = form.querySelector('[data-fund-choice]');
        const fields = form.querySelector('[data-new-fund-fields]');
        const update = () => {
            const isNew = choice.value === '__NEW__';
            fields.hidden = !isNew;
            fields.querySelectorAll('input').forEach(input => {
                input.disabled = !isNew;
                input.required = isNew;
            });
        };
        choice.addEventListener('change', update);
        update();
    });
    const search = document.querySelector('[data-navigation-search]');
    if (search) {
        search.hidden = false;
        const input = search.querySelector('input');
        const results = search.querySelector('.navigation-results');
        const normalize = value => value.normalize('NFD').replace(/[\u0300-\u036f]/g, '').replace(/đ/gi, 'd').toLowerCase();
        const options = [...sidebar.querySelectorAll('.sidebar-nav a[href]')].map(link => ({
            title: link.querySelector('.nav-label')?.textContent.trim() || link.textContent.trim(), href: link.getAttribute('href')
        }));
        const hide = () => { results.hidden = true; input.setAttribute('aria-expanded', 'false'); };
        input.addEventListener('input', () => {
            results.replaceChildren();
            const query = normalize(input.value.trim());
            if (!query) { hide(); return; }
            const matches = options.filter(option => normalize(option.title).includes(query));
            for (const option of matches) {
                const link = document.createElement('a');
                link.href = option.href; link.textContent = option.title;
                results.append(link);
            }
            if (!matches.length) { const empty = document.createElement('p'); empty.textContent = 'Không tìm thấy chức năng phù hợp.'; results.append(empty); }
            results.hidden = false; input.setAttribute('aria-expanded', 'true');
        });
        input.addEventListener('keydown', event => {
            if (event.key === 'Escape') hide();
            if (event.key === 'ArrowDown') { event.preventDefault(); results.querySelector('a')?.focus(); }
            if (event.key === 'Enter') { event.preventDefault(); results.querySelector('a')?.click(); }
        });
        search.addEventListener('focusout', event => { if (!search.contains(event.relatedTarget)) hide(); });
        document.addEventListener('click', event => { if (!search.contains(event.target)) hide(); });
    }
})();
