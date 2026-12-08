document.querySelectorAll("[data-resident-picker]").forEach(picker => {
    const query = picker.querySelector("[data-resident-query]");
    const button = picker.querySelector("[data-resident-search]");
    const results = picker.querySelector("[data-resident-results]");
    const status = picker.querySelector("[data-resident-status]");
    let pending;

    async function search() {
        pending?.abort();
        const request = new AbortController();
        pending = request;
        const url = new URL(picker.dataset.url, document.baseURI);
        url.searchParams.set("q", query.value.trim());
        if (picker.dataset.householdId) {
            url.searchParams.set("householdId", picker.dataset.householdId);
        }
        results.replaceChildren(new Option("Chọn nhân khẩu", ""));
        status.textContent = "Đang tra cứu…";
        try {
            const response = await fetch(url, {signal: request.signal, headers: {Accept: "application/json"}});
            if (!response.ok) {
                throw new Error("Lookup failed");
            }
            const residents = await response.json();
            if (pending !== request) {
                return;
            }
            for (const resident of residents) {
                results.add(new Option(resident.label, resident.id));
            }
            status.textContent = residents.length === 0 ? "Không tìm thấy nhân khẩu." : "";
        } catch (error) {
            if (pending === request && error.name !== "AbortError") {
                status.textContent = "Không thể tra cứu nhân khẩu. Hãy thử lại.";
            }
        }
    }

    button.addEventListener("click", search);
    query.addEventListener("keydown", event => {
        if (event.key === "Enter") {
            event.preventDefault();
            search();
        }
    });
    search();
});
