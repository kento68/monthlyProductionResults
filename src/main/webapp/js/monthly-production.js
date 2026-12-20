/* 月次ﾀﾞｯｼｭﾎﾞｰﾄﾞ。入力はｻｰﾊﾞｰでも再検証し、表示値はJSPの実集計のみを使用する。 */
(() => {
    'use strict';
    const form = document.getElementById('monthlySearch');
    const monthInput = document.getElementById('month');
    // 表示設定だけをﾌﾞﾗｳｻﾞｰに保存する。実績･検索値･個人情報は保存しない。
    const layoutKey = 'monthly.workspace.v2.';

    function preference(key, fallback) {
        try {
            const value = localStorage.getItem(layoutKey + key);
            return value === null ? fallback : value;
        } catch (e) {
            return fallback;
        }
    }

    function remember(key, value) {
        try {
            localStorage.setItem(layoutKey + key, value);
        } catch (e) {
            /* 保存不可でも操作を継続する。 */ }
    }
    const ribbon = document.getElementById('searchRibbon'),
        sidebarButton = document.getElementById('sidebarToggle');
    const viewInfo = {
        overview: ['概要', '生産指標と日別推移を、ｸﾞﾙｰﾌﾟごとに確認します。'],
        defects: ['不良分析', '不良数量･ﾛｽ金額の上位項目と、品番別の内訳を確認します。'],
        comparison: ['作業者･品番', '棒を選択すると、その作業者･品番で絞り込みます。'],
        machines: ['機械稼働', '月全体の実績時間と、機械ごとの予定稼働日数を比較します。'],
        details: ['実績明細', '検索条件に該当する日報を確認します。見出しで並べ替えできます。'],
        reports: ['原本･日別帳票', '日別数値と品番別の不良分類を一覧で確認します。'],
        operating: ['稼働計算', '成形の正味稼働時間と、日別の可動率を計算します。'],
        settings: ['取込･稼働計画', 'AsuPlusの取込と、機械ごとの予定稼働日数を設定します。']
    };
    let displayMode = preference('displayMode', 'grouped');
    let currentView = 'overview';
    const viewPanels = Array.from(document.querySelectorAll('[data-workspace-view]'));

    function sidebar(collapsed) {
        document.body.classList.toggle('sidebar-collapsed', collapsed);
        sidebarButton.setAttribute('aria-expanded', String(!collapsed));
        sidebarButton.setAttribute('aria-label', collapsed ? '左ﾒﾆｭｰを広げる' : '左ﾒﾆｭｰを縮める');
        remember('sidebar', String(collapsed));
    }
    sidebar(preference('sidebar', 'false') === 'true');
    sidebarButton.addEventListener('click', () => sidebar(!document.body.classList.contains('sidebar-collapsed')));
    document.getElementById('sidebarClose').addEventListener('click', () => sidebar(true));
    ribbon.open = preference('ribbon', 'false') === 'true';
    ribbon.addEventListener('toggle', () => remember('ribbon', String(ribbon.open)));
    // 閉じたﾘﾎﾞﾝ内の入力ｴﾗｰでも、対象欄へ移動して修正できるようにする。
    form.addEventListener('invalid', () => {
        ribbon.open = true;
    }, true);
    document.querySelectorAll('.sidebar nav a[title]').forEach(a => a.setAttribute('aria-label', a.title));

    function selectView(view, target, moveFocus) {
        if (!viewInfo[view]) view = 'overview';
        if (view !== 'overview' && !viewPanels.some(p => p.dataset.workspaceView === view)) view = 'overview';
        currentView = view;
        // 統合版でも設定･補助計算は選択時だけ開き、実績の一覧を中心に表示する。
        viewPanels.forEach(panel => {
            const reportPanel = !['settings', 'operating'].includes(panel.dataset.workspaceView);
            panel.hidden = displayMode === 'integrated' && reportPanel ? false : panel.dataset.workspaceView !== view;
            if (displayMode === 'integrated' && reportPanel && panel.tagName === 'DETAILS') panel.open = true;
        });
        document.body.classList.toggle('integrated-layout', displayMode === 'integrated');
        document.querySelectorAll('[data-display-mode]').forEach(button => {
            button.setAttribute('aria-pressed', String(button.dataset.displayMode === displayMode));
        });
        document.getElementById('workspaceTitle').textContent = viewInfo[view][0];
        document.getElementById('workspaceDescription').textContent = viewInfo[view][1];
        document.querySelectorAll('.sidebar nav a[href^="#"]').forEach(a => {
            const panel = document.getElementById(a.getAttribute('href').slice(1));
            const active = panel && panel.dataset.workspaceView === view;
            a.classList.toggle('active', Boolean(active));
            if (active) a.setAttribute('aria-current', 'page');
            else a.removeAttribute('aria-current');
        });
        try {
            sessionStorage.setItem(layoutKey + 'view', view);
        } catch (e) {
            /* 非永続ﾓｰﾄﾞでも画面を切り替える。 */ }
        if (target && target.tagName === 'DETAILS') target.open = true;
        if (moveFocus) {
            const heading = document.getElementById('workspaceTitle');
            heading.focus({
                preventScroll: true
            });
            if (displayMode === 'integrated' && target) target.scrollIntoView({
                behavior: 'smooth',
                block: 'start'
            });
            else window.scrollTo({
                top: 0,
                behavior: 'smooth'
            });
        }
    }
    // 表示方式だけを切り替え、取得済みの同じ集計結果を使うため再検索による数値差を生まない。
    document.querySelectorAll('[data-display-mode]').forEach(button => {
        button.addEventListener('click', () => {
            displayMode = button.dataset.displayMode;
            remember('displayMode', displayMode);
            selectView(currentView, null, false);
        });
    });
    // 各ｸﾞﾗﾌ･指標ｸﾞﾙｰﾌﾟの開閉。見出しを残すため、いつでもその場で再表示できる。
    const collapsible = [];
    document.querySelectorAll('.panel > .panel-heading').forEach((heading, index) => {
        const panel = heading.parentElement;
        if (!panel.id) panel.id = 'workspacePanel' + index;
        const button = document.createElement('button');
        button.type = 'button';
        button.className = 'panel-collapse no-print';
        button.setAttribute('aria-controls', panel.id);
        heading.appendChild(button);
        const caption = heading.querySelector('h2').textContent.trim();

        function collapse(value) {
            panel.classList.toggle('is-collapsed', value);
            button.textContent = value ? '＋ 開く' : '− 閉じる';
            button.setAttribute('aria-expanded', String(!value));
            button.setAttribute('aria-label', caption + (value ? 'を開く' : 'を閉じる'));
            remember('panel.' + panel.id, String(value));
        }
        collapse(preference('panel.' + panel.id, 'false') === 'true');
        button.addEventListener('click', () => collapse(!panel.classList.contains('is-collapsed')));
        collapsible.push({
            panel,
            collapse
        });
    });
    document.getElementById('resetLayout').addEventListener('click', () => {
        displayMode = 'grouped';
        remember('displayMode', displayMode);
        sidebar(false);
        ribbon.open = false;
        collapsible.forEach(item => item.collapse(false));
        selectView('overview', null, true);
        history.replaceState(null, '', location.pathname + location.search + '#overview');
    });
    let savedView = 'overview';
    try {
        savedView = sessionStorage.getItem(layoutKey + 'view') || 'overview';
    } catch (e) {
        /* 初期表示を使用する。 */ }
    const initialTarget = document.getElementById(location.hash.slice(1));
    const operating = document.getElementById('operating');
    selectView(initialTarget && initialTarget.dataset.workspaceView ? initialTarget.dataset.workspaceView : operating && operating.open ? 'operating' : savedView, initialTarget, false);
    const invalid = /[<>"'`\\;&|\x00-\x1f\x7f]/;
    // 全角英数字･全角ｽﾍﾟｰｽを半角へ変換し、連続空白を整理する。不正文字は除去せず通知する。
    function normalize(value) {
        return value.replace(/\u3000/g, ' ').replace(/[！-～]/g, c => String.fromCharCode(c.charCodeAt(0) - 0xFEE0)).trim().replace(/ +/g, ' ');
    }

    function calendar() {
        const [year, month] = monthInput.value.split('-').map(Number);
        return {
            year,
            month,
            last: new Date(year, month, 0).getDate()
        };
    }
    // 条件を編集中に旧集計を新条件の結果と誤認しないよう、検索待ちを表示する。
    function pending() {
        const state = document.getElementById('filterState');
        state.textContent = '条件変更あり：検索ﾎﾞﾀﾝで反映してください';
        state.classList.add('pending');
    }
    form.addEventListener('input', pending);
    form.addEventListener('change', pending);

    function wholeMonth() {
        document.getElementById('firstDay').value = 1;
        document.getElementById('lastDay').value = calendar().last;
        document.querySelectorAll('[data-week]').forEach(b => b.classList.toggle('active', b.dataset.week === '0'));
    }
    // 日曜始まりのｶﾚﾝﾀﾞｰ週。月外の日は含めず、第6週が存在しない月は選択を止める。
    document.querySelectorAll('[data-week]').forEach(button => button.addEventListener('click', () => {
        if (!monthInput.reportValidity()) return;
        const {
            year,
            month,
            last
        } = calendar(), week = Number(button.dataset.week);
        const first = week === 0 ? 1 : 1 - new Date(year, month - 1, 1).getDay() + (week - 1) * 7;
        const end = week === 0 ? last : Math.min(last, first + 6);
        if (first > last || end < 1) {
            alert('その週は対象月に存在しません。');
            return;
        }
        document.getElementById('firstDay').value = Math.max(1, first);
        document.getElementById('lastDay').value = end;
        document.querySelectorAll('[data-week]').forEach(b => b.classList.toggle('active', b === button));
        pending();
    }));
    // 月変更時は旧月末日の残存を防ぐため、新しい月の全期間へ戻す。
    monthInput.addEventListener('change', () => {
        if (monthInput.checkValidity()) wholeMonth();
        pending();
    });
    [
        ['previousMonth', -1],
        ['nextMonth', 1]
    ].forEach(entry => document.getElementById(entry[0]).addEventListener('click', () => {
        if (!monthInput.reportValidity()) return;
        const current = calendar(),
            date = new Date(current.year, current.month - 1 + entry[1], 1);
        if (date.getFullYear() < 2000 || date.getFullYear() > 2099) return;
        monthInput.value = date.getFullYear() + '-' + String(date.getMonth() + 1).padStart(2, '0');
        wholeMonth();
        form.requestSubmit();
    }));
    const sourceInput = document.getElementById('source'),
        kindInput = document.getElementById('kind');
    const groupInput = document.getElementById('productionGroup');

    function syncGroup() {
        const allowed = groupInput.value === 'rubber' ? ['all', 'moldingG', 'finishing'] :
            groupInput.value === 'resin' ? ['all', 'molding', 'assembly'] : ['all', 'molding', 'moldingG', 'finishing', 'assembly'];
        Array.from(sourceInput.options).forEach(option => {
            option.disabled = !allowed.includes(option.value);
        });
        if (!allowed.includes(sourceInput.value)) sourceInput.value = 'all';
        Array.from(kindInput.options).forEach(option => {
            option.disabled = groupInput.value === 'rubber' && option.value.startsWith('組立');
        });
        if (groupInput.value === 'rubber' && kindInput.value.startsWith('組立')) kindInput.value = '工程実績';
    }
    syncGroup();
    groupInput.addEventListener('change', () => {
        syncGroup();
        ['part', 'process', 'worker', 'machine', 'selectedDefect'].forEach(id => {
            document.getElementById(id).value = '';
        });
    });
    // 取得元と集計区分を連動し、組立を工程実績として検索することを防ぐ。
    sourceInput.addEventListener('change', () => {
        if (sourceInput.value === 'assembly' && kindInput.value === '工程実績') kindInput.value = '組立完成品';
        if (['molding', 'moldingG', 'finishing'].includes(sourceInput.value)) kindInput.value = '工程実績';
        document.getElementById('machine').value = '';
    });
    kindInput.addEventListener('change', () => {
        if (kindInput.value.startsWith('組立')) sourceInput.value = 'assembly';
        else if (sourceInput.value === 'assembly') sourceInput.value = 'all';
        document.getElementById('machine').value = '';
    });
    document.getElementById('resetFilters').addEventListener('click', () => {
        if (!monthInput.reportValidity()) return;
        sourceInput.value = 'all';
        kindInput.value = '工程実績';
        form.querySelector('[name=excludeSpecial]').checked = false;
        ['part', 'process', 'worker', 'machine', 'selectedDefect'].forEach(id => {
            document.getElementById(id).value = '';
        });
        wholeMonth();
        form.requestSubmit();
    });
    form.addEventListener('submit', event => {
        const first = Number(normalize(document.getElementById('firstDay').value));
        const last = Number(normalize(document.getElementById('lastDay').value));
        if (!Number.isInteger(first) || !Number.isInteger(last) || first < 1 || last > calendar().last || first > last) {
            event.preventDefault();
            alert('対象月内で、開始日から終了日までを正しく入力してください。');
        }
    });
    // 不良項目を選択したら検索条件を維持して再集計し、該当する品番別内訳へ移動する。
    document.querySelectorAll('[data-defect]').forEach(button => button.addEventListener('click', () => {
        document.getElementById('selectedDefect').value = button.dataset.defect;
        form.action = form.action.split('#')[0] + '#defectFocus';
        form.requestSubmit();
    }));
    // 左ﾒﾆｭｰで必要なｸﾞﾙｰﾌﾟだけを表示する。補助表へのﾘﾝｸも同じ経路を使う。
    document.querySelectorAll('a[href^="#"]').forEach(link => link.addEventListener('click', event => {
        const id = link.getAttribute('href').slice(1),
            target = document.getElementById(id);
        if (!target) return;
        event.preventDefault();
        const owner = target.closest('[data-workspace-view]');
        selectView(owner ? owner.dataset.workspaceView : 'overview', target, true);
        history.replaceState(null, '', location.pathname + location.search + '#' + id);
        if (target.tagName === 'DETAILS') target.scrollIntoView({
            behavior: 'smooth',
            block: 'start'
        });
    }));
    document.querySelectorAll('.edit-plan').forEach(button => button.addEventListener('click', () => {
        selectView('settings', document.getElementById('settings'), false);
        history.replaceState(null, '', location.pathname + location.search + '#settings');
        document.getElementById('planSource').value = button.dataset.source;
        document.getElementById('planMachine').value = button.dataset.machine;
        document.getElementById('planDay').value = button.dataset.day;
        document.getElementById('planNight').value = button.dataset.night;
        document.getElementById('planForm').scrollIntoView({
            behavior: 'smooth',
            block: 'center'
        });
    }));
    // 登録･検索前に表記を統一する。改行･制御文字･HTMLに影響する文字は入力ｴﾗｰにする。
    document.querySelectorAll('form').forEach(target => target.addEventListener('submit', event => {
        for (const input of target.querySelectorAll('input:not([type=file]):not([type=hidden])')) {
            input.value = normalize(input.value);
            if (invalid.test(input.value)) {
                event.preventDefault();
                alert('使用できない文字が含まれています。');
                input.focus();
                return;
            }
        }
        if (target.id === 'planForm') {
            const m = target.elements.month.value.split('-').map(Number),
                max = new Date(m[0], m[1], 0).getDate();
            for (const key of ['dayDays', 'nightDays'])
                if (!/^\d{1,2}$/.test(target.elements[key].value) || Number(target.elements[key].value) > max) {
                    event.preventDefault();
                    alert('予定稼働日数は0～月末日数で入力してください。');
                    return;
                }
        }
        // Eclipse付属の旧JavaScript検証器でも解釈できるよう、未選択を明示的に判定する。
        if (target.enctype === 'multipart/form-data' && target.elements.asuplus.files.length > 0 &&
            target.elements.asuplus.files[0].size > 10 * 1024 * 1024) {
            event.preventDefault();
            alert('CSVは10MB以下にしてください。');
        }
    }));
    // 印刷するのは選択中のｸﾞﾙｰﾌﾟ。閉じたｸﾞﾗﾌも印刷時だけ開き、終了後に戻す。
    let printCollapsed = [],
        printDetails = [];
    window.addEventListener('beforeprint', () => {
        printCollapsed = collapsible.filter(item => item.panel.classList.contains('is-collapsed'));
        printCollapsed.forEach(item => item.panel.classList.remove('is-collapsed'));
        printDetails = Array.from(document.querySelectorAll('details[data-workspace-view]:not([hidden]):not([open])'));
        printDetails.forEach(item => {
            item.open = true;
        });
    });
    window.addEventListener('afterprint', () => {
        printCollapsed.forEach(item => item.panel.classList.add('is-collapsed'));
        printDetails.forEach(item => {
            item.open = false;
        });
    });
    document.getElementById('printReport').addEventListener('click', () => window.print());

    // 明細は表示だけをﾍﾟｰｼﾞ分割する。CSVにはｻｰﾊﾞｰで同条件の全行を出力する。
    const detailTable = document.getElementById('detailTable');
    if (detailTable) {
        const body = detailTable.tBodies[0],
            rows = Array.from(body.rows),
            size = document.getElementById('pageSize');
        const previous = document.getElementById('previousPage'),
            next = document.getElementById('nextPage'),
            buttons = document.getElementById('pageButtons');
        let page = 1,
            sortColumn = -1,
            ascending = true;

        function showPage() {
            const count = Number(size.value),
                pages = Math.max(1, Math.ceil(rows.length / count));
            page = Math.min(page, pages);
            const start = (page - 1) * count,
                end = Math.min(page * count, rows.length);
            rows.forEach((row, i) => {
                row.hidden = i < start || i >= end;
                row.cells[0].textContent = String(i + 1);
            });
            document.getElementById('pageSummary').textContent = '全 ' + rows.length.toLocaleString() + ' 件　' + (rows.length ? start + 1 : 0) + '–' + end + ' 件を表示';
            previous.disabled = page <= 1;
            next.disabled = page >= pages;
            buttons.textContent = '';
            const first = Math.max(1, Math.min(page - 2, pages - 4)),
                last = Math.min(pages, first + 4);
            for (let p = first; p <= last; p++) {
                const button = document.createElement('button');
                button.type = 'button';
                button.textContent = String(p);
                button.setAttribute('aria-label', p + 'ﾍﾟｰｼﾞ');
                button.classList.toggle('active', p === page);
                if (p === page) button.setAttribute('aria-current', 'page');
                button.addEventListener('click', () => {
                    page = p;
                    showPage();
                });
                buttons.appendChild(button);
            }
        }
        previous.addEventListener('click', () => {
            page--;
            showPage();
        });
        next.addEventListener('click', () => {
            page++;
            showPage();
        });
        size.addEventListener('change', () => {
            page = 1;
            showPage();
        });
        detailTable.querySelectorAll('[data-sort]').forEach(button => button.addEventListener('click', () => {
            const column = Number(button.dataset.sort);
            ascending = column === sortColumn ? !ascending : true;
            sortColumn = column;
            rows.sort((a, b) => {
                const x = a.cells[column],
                    y = b.cells[column];
                const order = button.dataset.numeric ? Number(x.dataset.value) - Number(y.dataset.value) : x.textContent.localeCompare(y.textContent, 'ja', {
                    numeric: true
                });
                return ascending ? order : -order;
            });
            rows.forEach(row => body.appendChild(row));
            detailTable.querySelectorAll('th[aria-sort]').forEach(th => th.removeAttribute('aria-sort'));
            button.parentElement.setAttribute('aria-sort', ascending ? 'ascending' : 'descending');
            page = 1;
            showPage();
        }));
        showPage();
    }
    // SVGへの文字挿入はtextContentを使用し、DB由来の名称をHTMLとして解釈させない。
    function draw(parent, tag, attrs, text) {
        const node = document.createElementNS('http://www.w3.org/2000/svg', tag);
        Object.entries(attrs).forEach(([key, value]) => node.setAttribute(key, value));
        if (text !== undefined) node.textContent = text;
        parent.appendChild(node);
        return node;
    }

    function label(parent, x, y, text, anchor) {
        return draw(parent, 'text', {
            x,
            y,
            'text-anchor': anchor || 'middle'
        }, text);
    }
    // 目盛を1･2･2.5･5の倍数へ揃え、端数の軸ﾗﾍﾞﾙで数量を読み違えないようにする。
    function axisMaximum(maximum, ticks) {
        const rough = Math.max(maximum, 1) / ticks,
            power = Math.pow(10, Math.floor(Math.log10(rough)));
        const step = [1, 2, 2.5, 5, 10].find(n => n >= rough / power) * power;
        return step * ticks;
    }
    const colors = {
        blue: '#20a7fc',
        green: '#25d39d',
        purple: '#9d7ff5'
    };
    // 比較ｸﾞﾗﾌ。未設定の計画を0%とせず「—」にし、100%超も切り捨てない。
    document.querySelectorAll('.vertical-chart').forEach((chart, index) => {
        const svg = chart.querySelector('svg'),
            items = Array.from(chart.querySelectorAll('.chart-data span'));
        svg.setAttribute('aria-label', chart.dataset.chartTitle + (chart.dataset.color === 'purple' ? '。月全体の計画と実績から計算。' : '。棒を選ぶと絞込み。') + '詳細値は各棒の説明を参照。');
        if (!items.length) {
            label(svg, 265, 65, '該当ﾃﾞｰﾀなし');
            return;
        }
        const values = items.map(item => item.dataset.value === '' ? null : Number(item.dataset.value));
        const max = axisMaximum(Math.max(chart.dataset.color === 'purple' ? 100 : 1, ...values.filter(v => v !== null)) * 1.05, 3);
        const left = 35,
            right = 520,
            bottom = 97,
            top = 18,
            step = (right - left) / items.length;
        const defs = draw(svg, 'defs', {}),
            gradient = draw(defs, 'linearGradient', {
                id: 'barGradient' + index,
                x1: 0,
                y1: 0,
                x2: 0,
                y2: 1
            });
        draw(gradient, 'stop', {
            offset: '0%',
            'stop-color': colors[chart.dataset.color]
        });
        draw(gradient, 'stop', {
            offset: '100%',
            'stop-color': colors[chart.dataset.color],
            'stop-opacity': .62
        });
        for (let tick = 0; tick <= 3; tick++) {
            const y = bottom - (bottom - top) * tick / 3;
            draw(svg, 'line', {
                x1: left,
                y1: y,
                x2: right,
                y2: y,
                stroke: '#28485f',
                'stroke-width': .7
            });
            label(svg, left - 6, y + 3, (max * tick / 3).toFixed(chart.dataset.color === 'purple' ? 0 : 1) + '%', 'end');
        }
        items.forEach((item, i) => {
            const x = left + step * (i + .5),
                v = values[i],
                height = v === null ? 0 : v / max * (bottom - top);
            const group = draw(svg, 'g', {}),
                shortName = item.dataset.label.replace(/^.* \/ /, '');
            const description = item.dataset.label + '：' + (v === null ? '計画または実績時間が未設定' : v.toFixed(2) + '%');
            draw(group, 'title', {}, description);
            group.setAttribute('aria-label', description);
            draw(group, 'rect', {
                x: x - step * .32,
                y: bottom - height,
                width: step * .64,
                height,
                rx: 1,
                fill: 'url(#barGradient' + index + ')'
            });
            label(group, x, v === null ? bottom - 8 : bottom - height - 5, v === null ? '—' : v.toFixed(1) + '%');
            // 品番の末尾まで区別できる省略にする。全文はﾎﾊﾞｰ･読み上げで確認できる。
            const shortLabel = shortName.length > 8 ? (item.dataset.filter === 'part' ? shortName.slice(0, 3) + '…' + shortName.slice(-4) : shortName.slice(0, 7) + '…') : shortName;
            label(group, x, bottom + 19, shortLabel);
            if (item.dataset.filter && item.dataset.label !== '未設定') {
                group.setAttribute('class', 'chart-filter');
                group.setAttribute('role', 'button');
                group.setAttribute('tabindex', '0');
                const select = () => {
                    document.getElementById(item.dataset.filter).value = item.dataset.label;
                    form.requestSubmit();
                };
                group.addEventListener('click', select);
                group.addEventListener('keydown', event => {
                    if (event.key === 'Enter' || event.key === ' ') {
                        event.preventDefault();
                        select();
                    }
                });
            }
        });
    });
    // 良否構成。0件の場合は背景ﾘﾝｸﾞのみ表示し、存在しない比率を作らない。
    const donut = document.getElementById('compositionChart');
    if (donut) {
        const good = Number(donut.dataset.good),
            bad = Number(donut.dataset.bad),
            total = good + bad,
            circumference = 2 * Math.PI * 71;
        draw(donut, 'circle', {
            cx: 90,
            cy: 90,
            r: 71,
            fill: 'none',
            stroke: '#244259',
            'stroke-width': 27
        });
        if (total > 0) {
            draw(donut, 'circle', {
                cx: 90,
                cy: 90,
                r: 71,
                fill: 'none',
                stroke: '#24cd97',
                'stroke-width': 27
            });
            if (bad > 0) draw(donut, 'circle', {
                cx: 90,
                cy: 90,
                r: 71,
                fill: 'none',
                stroke: '#ff6679',
                'stroke-width': 27,
                'stroke-dasharray': (circumference * bad / total) + ' ' + circumference,
                transform: 'rotate(-90 90 90)'
            });
        }
        draw(donut, 'title', {}, '良品 ' + good.toLocaleString() + ' 個 / 不良 ' + (donut.dataset.finished === 'true' ? '対象外' : bad.toLocaleString() + ' 個'));
    }
    // 日別推移は月全日を保持し、検索期間を淡色で示す。率未定義の日は線を切る。
    const svg = document.getElementById('dailyChart'),
        table = document.getElementById('dailyValues');
    if (!svg || !table) return;
    const good = Array.from(table.querySelectorAll('[data-good]')).map(c => Number(c.dataset.good));
    const bad = Array.from(table.querySelectorAll('[data-bad]')).map(c => Number(c.dataset.bad));
    const rates = Array.from(table.querySelectorAll('[data-rate]')).map(c => c.dataset.rate === '' ? null : Number(c.dataset.rate));
    const totals = good.map((n, i) => n + bad[i]);
    const max = axisMaximum(Math.max(1, ...totals) * 1.05, 4),
        maxRate = axisMaximum(Math.max(1, ...rates.filter(n => n !== null)) * 1.05, 4);
    const left = 46,
        right = 678,
        top = 18,
        bottom = 157,
        step = (right - left) / good.length;
    good.forEach((qty, index) => {
        const day = index + 1;
        if (day >= Number(table.dataset.first) && day <= Number(table.dataset.last)) {
            draw(svg, 'rect', {
                x: left + step * index,
                y: top,
                width: step,
                height: bottom - top,
                fill: '#1a7193',
                'fill-opacity': .1
            });
            Array.from(table.rows).forEach(row => {
                if (row.cells[day]) row.cells[day].classList.add('period-day');
            });
        }
        if (index % 2 === 0) label(svg, left + step * (index + .5), bottom + 18, calendar().month + '/' + day);
        draw(svg, 'line', {
            x1: left + step * (index + .5),
            y1: top,
            x2: left + step * (index + .5),
            y2: bottom,
            stroke: '#234256',
            'stroke-width': .4
        });
    });
    for (let tick = 0; tick <= 4; tick++) {
        const y = bottom - (bottom - top) * tick / 4;
        draw(svg, 'line', {
            x1: left,
            y1: y,
            x2: right,
            y2: y,
            stroke: '#2b4c64',
            'stroke-width': .6
        });
        label(svg, left - 7, y + 3, Math.round(max * tick / 4).toLocaleString(), 'end');
        label(svg, right + 7, y + 3, (maxRate * tick / 4).toFixed(1), 'start');
    }
    label(svg, left, 10, '数量（個）', 'start');
    label(svg, right, 10, '不良率（%）', 'end');

    function series(values, limit, color, dashed) {
        let points = [];
        const flush = () => {
            if (points.length) draw(svg, 'polyline', {
                points: points.join(' '),
                fill: 'none',
                stroke: color,
                'stroke-width': 1.8,
                'stroke-dasharray': dashed ? '4 3' : 'none'
            });
            points = [];
        };
        values.forEach((v, i) => {
            if (v === null) {
                flush();
                return;
            }
            const x = left + step * (i + .5),
                y = bottom - v / limit * (bottom - top);
            points.push(x + ',' + y);
            if (!dashed) draw(svg, 'circle', {
                cx: x,
                cy: y,
                r: 2.7,
                fill: color
            });
        });
        flush();
    }
    series(totals, max, '#20a7fc', false);
    series(good, max, '#25d39d', false);
    series(bad, max, '#ff6679', false);
    series(rates, maxRate, '#ffbd57', true);
    // 透明な日別領域に実数を添え、細い点を狙わずﾎﾊﾞｰで数値を確認できるようにする。
    good.forEach((qty, i) => {
        const hit = draw(svg, 'rect', {
            x: left + step * i,
            y: top,
            width: step,
            height: bottom - top,
            fill: 'transparent'
        });
        draw(hit, 'title', {}, (i + 1) + '日：総生産 ' + totals[i].toLocaleString() + ' / 良品 ' + qty.toLocaleString() + ' / 不良 ' + bad[i].toLocaleString() + ' / 不良率 ' + (rates[i] === null ? '—' : rates[i].toFixed(2) + '%'));
    });
})();
