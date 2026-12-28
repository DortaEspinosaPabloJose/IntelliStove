const REFRESH_INTERVAL_MS = 2000;
const MAX_CHART_POINTS = 24;
const MAX_VISIBLE_TASKS = 4;
const SVG_NS = "http://www.w3.org/2000/svg";

const TASK_DEFINITIONS = {
    START_AT_LEVEL: {
        label: "Cook at level",
        fields: [
            {name: "level", label: "Level (1–5)", type: "number", min: 1, max: 5, step: 1, value: 3},
            {name: "durationMinutes", label: "Duration (minutes)", type: "number", min: 1, max: 1440, step: 1, value: 15}
        ]
    },
    BAKE_AT_TEMPERATURE: {
        label: "Bake at temperature",
        fields: [
            {name: "targetTemperature", label: "Target temperature (°C, 40–300)", type: "number", min: 40, max: 300, step: 5, value: 180},
            {name: "durationMinutes", label: "Duration (minutes)", type: "number", min: 1, max: 1440, step: 1, value: 30}
        ]
    },
    START_PROGRAM: {
        label: "Start program",
        fields: [
            {name: "program", label: "Program", type: "select", options: ["ECO", "NORMAL", "INTENSE"], value: "NORMAL"},
            {name: "durationMinutes", label: "Duration (minutes)", type: "number", min: 1, max: 1440, step: 1, value: 30}
        ]
    },
    SUPER_COOL: {
        label: "Super cool",
        fields: [
            {name: "durationMinutes", label: "Duration (minutes)", type: "number", min: 1, max: 1440, step: 1, value: 15}
        ]
    },
    KEEP_WARM: {
        label: "Keep warm",
        fields: [
            {name: "targetTemperature", label: "Target temperature (°C, 30–100)", type: "number", min: 30, max: 100, step: 5, value: 60},
            {name: "durationMinutes", label: "Duration (minutes)", type: "number", min: 1, max: 1440, step: 1, value: 20}
        ]
    },
    PREHEAT: {
        label: "Preheat",
        fields: [
            {name: "targetTemperature", label: "Target temperature (°C, 40–300)", type: "number", min: 40, max: 300, step: 5, value: 180}
        ]
    },
    DELAYED_START: {
        label: "Delayed start",
        fields: [
            {name: "delayMinutes", label: "Delay (minutes)", type: "number", min: 1, max: 1440, step: 1, value: 5},
            {name: "durationMinutes", label: "Run duration (minutes)", type: "number", min: 1, max: 1440, step: 1, value: 15}
        ]
    },
    AUTO_SHUTOFF: {
        label: "Auto shutoff",
        fields: [
            {name: "durationMinutes", label: "Duration (minutes)", type: "number", min: 1, max: 1440, step: 1, value: 10}
        ]
    },
    DEFROST: {
        label: "Defrost",
        fields: [
            {name: "durationMinutes", label: "Duration (minutes)", type: "number", min: 1, max: 1440, step: 1, value: 20}
        ]
    },
    ECO_MODE: {
        label: "Eco mode",
        fields: [
            {name: "durationMinutes", label: "Duration (minutes)", type: "number", min: 1, max: 1440, step: 1, value: 30}
        ]
    }
};

const grid = document.getElementById("appliance-grid");
const emptyState = document.getElementById("empty-state");
const statusElement = document.getElementById("connection-status");
const taskModal = document.getElementById("task-modal");
const taskModalSubtitle = document.getElementById("task-modal-subtitle");
const taskModalClose = document.getElementById("task-modal-close");
const taskCancelButton = document.getElementById("task-cancel-button");
const taskForm = document.getElementById("task-form");
const taskFormError = document.getElementById("task-form-error");
const taskTypeField = document.getElementById("task-type-field");
const taskTypeSelect = document.getElementById("task-type-select");
const taskFields = document.getElementById("task-fields");
const flushButton = document.getElementById("flush-button");
const flushModal = document.getElementById("flush-modal");
const flushModalClose = document.getElementById("flush-modal-close");
const flushCancelButton = document.getElementById("flush-cancel-button");
const flushConfirmButton = document.getElementById("flush-confirm-button");
const flushForm = document.getElementById("flush-form");
const flushFullReset = document.getElementById("flush-full-reset");
const flushFullResetWarning = document.getElementById("flush-full-reset-warning");
const flushError = document.getElementById("flush-error");
const adminMessage = document.getElementById("admin-message");

let refreshInProgress = false;
let modalAppliance = null;

async function refreshDashboard() {
    if (refreshInProgress) {
        return;
    }
    refreshInProgress = true;
    try {
        const response = await fetch("/api/appliances", {cache: "no-store"});
        if (!response.ok) {
            throw new Error(`HTTP ${response.status}`);
        }
        const appliances = await response.json();
        const cards = await Promise.all(
            appliances.map((appliance) => loadApplianceDetails(appliance))
        );
        renderAppliances(cards);
        setConnectionStatus(`Live · updated ${new Date().toLocaleTimeString()}`, false);
    } catch (error) {
        setConnectionStatus(`Connection error: ${error.message}`, true);
    } finally {
        refreshInProgress = false;
    }
}

async function loadApplianceDetails(appliance) {
    const capabilities = appliance.capabilities || [];
    const supportsTracking = capabilities.includes("USAGE_TRACKING");
    const supportsTasks = capabilities.some((capability) => TASK_DEFINITIONS[capability]);
    const encodedId = encodeURIComponent(appliance.id);
    const [history, tracking, tasks] = await Promise.all([
        fetchJson(`/api/appliances/${encodedId}/telemetry`, []),
        supportsTracking
            ? fetchJson(`/api/appliances/${encodedId}/tracking`, {active: null, completed: []})
            : Promise.resolve({active: null, completed: []}),
        supportsTasks ? fetchJson(`/api/appliances/${encodedId}/tasks`, []) : Promise.resolve([])
    ]);
    return {
        appliance,
        history: Array.isArray(history) ? history : [],
        tracking: tracking || {active: null, completed: []},
        tasks: Array.isArray(tasks) ? tasks : []
    };
}

async function fetchJson(url, fallback) {
    try {
        const response = await fetch(url, {cache: "no-store"});
        if (!response.ok) {
            return fallback;
        }
        return await response.json();
    } catch (error) {
        return fallback;
    }
}

function renderAppliances(detailsList) {
    grid.replaceChildren();
    emptyState.hidden = detailsList.length > 0;
    detailsList.forEach((details) => {
        grid.appendChild(createApplianceCard(details));
    });
}

function createApplianceCard(details) {
    const {appliance, history, tracking, tasks} = details;
    const card = el("article", "appliance-card");

    const header = el("div", "card-header");
    const titleGroup = el("div");
    titleGroup.appendChild(el("h2", "card-title", appliance.name || appliance.id));
    titleGroup.appendChild(el("p", "card-meta", `${appliance.type || "appliance"} · ${appliance.id}`));
    header.appendChild(titleGroup);
    header.appendChild(createStateBadge(appliance.latestReading?.operatingState));
    card.appendChild(header);

    const latest = appliance.latestReading || null;
    const metrics = el("div", "metrics");
    metrics.appendChild(createMetric("Temperature", latest?.temperature));
    metrics.appendChild(createMetric("Power usage", latest?.powerUsage));
    card.appendChild(metrics);

    const recentHistory = history.slice(-MAX_CHART_POINTS);
    const charts = el("div", "charts");
    charts.appendChild(createSparkline(
        "Temperature trend",
        recentHistory.map((reading) => reading.temperature)
    ));
    charts.appendChild(createSparkline(
        "Power trend",
        recentHistory.map((reading) => reading.powerUsage)
    ));
    card.appendChild(charts);

    const capabilities = appliance.capabilities || [];
    if (capabilities.includes("USAGE_TRACKING")) {
        card.appendChild(createTrackingSection(appliance, tracking));
    }
    if (capabilities.some((capability) => TASK_DEFINITIONS[capability])) {
        card.appendChild(createTasksSection(appliance, tasks));
    }

    const footer = el("div", "card-footer");
    const readingCount = history.length === 1 ? "1 reading recorded" : `${history.length} readings recorded`;
    footer.appendChild(el("span", null, readingCount));
    footer.appendChild(el("span", null, formatLastUpdate(latest?.timestamp)));
    card.appendChild(footer);

    return card;
}

function createTrackingSection(appliance, tracking) {
    const section = el("section", "card-section tracking-section");
    section.appendChild(el("h3", "section-title", "Usage tracking"));

    const active = tracking.active || null;
    if (active) {
        const panel = el("div", "tracking-panel active");
        panel.appendChild(el("div", "tracking-summary-line", `Elapsed ${formatDuration(active.durationSeconds)}`));
        const stats = el("div", "tracking-stats");
        stats.appendChild(createStat("Current", formatTemperature(active.currentTemperature)));
        stats.appendChild(createStat("Average", formatTemperature(active.averageTemperature)));
        stats.appendChild(createStat("Min", formatTemperature(active.minimumTemperature)));
        stats.appendChild(createStat("Max", formatTemperature(active.maximumTemperature)));
        panel.appendChild(stats);
        panel.appendChild(el(
            "p",
            "muted-line",
            active.readingCount === 1
                ? "1 reading collected"
                : `${active.readingCount} readings collected`
        ));
        panel.appendChild(createButton(
            "Stop tracking",
            "button small danger",
            () => stopTracking(appliance.id)
        ));
        section.appendChild(panel);
    } else {
        section.appendChild(createButton(
            "Start tracking",
            "button small primary",
            () => startTracking(appliance.id)
        ));
    }

    const completed = tracking.completed || [];
    if (completed.length > 0) {
        const historyList = el("div", "tracking-history");
        completed.slice(0, 2).forEach((session) => {
            const line = el("div", "tracking-history-item");
            line.appendChild(el("span", null, `${formatDuration(session.durationSeconds)} · avg ${formatTemperature(session.averageTemperature)}`));
            line.appendChild(el("span", null, formatClock(session.startedAt)));
            historyList.appendChild(line);
        });
        section.appendChild(historyList);
    }
    return section;
}

function createTasksSection(appliance, tasks) {
    const section = el("section", "card-section tasks-section");
    const heading = el("div", "section-heading");
    heading.appendChild(el("h3", "section-title", "Automatic tasks"));
    heading.appendChild(createButton(
        "Add task",
        "button small secondary",
        () => openTaskModal(appliance)
    ));
    section.appendChild(heading);

    if (tasks.length === 0) {
        section.appendChild(el("p", "muted-line", "No tasks yet."));
        return section;
    }

    const visibleTasks = [...tasks].sort((left, right) => {
        const leftActive = isTaskActive(left) ? 0 : 1;
        const rightActive = isTaskActive(right) ? 0 : 1;
        if (leftActive !== rightActive) {
            return leftActive - rightActive;
        }
        if (leftActive === 0) {
            const leftPosition = Number.isFinite(left.queuePosition)
                ? left.queuePosition
                : Number.MAX_SAFE_INTEGER;
            const rightPosition = Number.isFinite(right.queuePosition)
                ? right.queuePosition
                : Number.MAX_SAFE_INTEGER;
            if (leftPosition !== rightPosition) {
                return leftPosition - rightPosition;
            }
            return new Date(left.createdAt).getTime() - new Date(right.createdAt).getTime();
        }
        return new Date(right.completedAt || right.createdAt).getTime()
            - new Date(left.completedAt || left.createdAt).getTime();
    }).slice(0, MAX_VISIBLE_TASKS);

    const list = el("div", "task-list");
    visibleTasks.forEach((task) => list.appendChild(createTaskItem(appliance.id, task)));
    section.appendChild(list);
    return section;
}

function createTaskItem(applianceId, task) {
    const definition = TASK_DEFINITIONS[task.type];
    const item = el("div", "task-item");

    const top = el("div", "task-item-header");
    top.appendChild(el("span", "task-name", definition ? definition.label : task.type));
    top.appendChild(el("span", `task-status status-${task.status.toLowerCase()}`, task.status));
    item.appendChild(top);

    item.appendChild(el("span", "task-parameters", formatTaskSummary(task)));
    item.appendChild(el("span", "task-timing", formatTaskTiming(task)));

    if (isTaskActive(task)) {
        item.appendChild(createButton(
            "Cancel task",
            "button tiny danger-outline",
            () => cancelTask(applianceId, task.id)
        ));
    }
    if (task.errorMessage) {
        item.appendChild(el("span", "task-error", task.errorMessage));
    }
    return item;
}

function createStat(label, value) {
    const stat = el("div", "tracking-stat");
    stat.appendChild(el("span", "tracking-stat-label", label));
    stat.appendChild(el("span", "tracking-stat-value", value));
    return stat;
}

function createMetric(label, value) {
    const metric = el("div", "metric");
    metric.appendChild(el("span", "metric-label", label));
    metric.appendChild(el("span", "metric-value", formatMeasurement(value)));
    return metric;
}

function createStateBadge(state) {
    const normalized = typeof state === "string" && state.trim()
        ? state.trim().toUpperCase()
        : "UNKNOWN";
    return el("span", `state-badge state-${normalized.toLowerCase()}`, normalized);
}

function createSparkline(label, values) {
    const chart = el("div", "chart");
    chart.appendChild(el("span", "chart-label", label));
    const finiteValues = values.filter(
        (value) => typeof value === "number" && Number.isFinite(value)
    );
    if (finiteValues.length < 2) {
        chart.appendChild(el(
            "p",
            "chart-empty",
            finiteValues.length === 1 ? formatMeasurement(finiteValues[0]) : "No data yet"
        ));
        return chart;
    }

    const minimum = Math.min(...finiteValues);
    const maximum = Math.max(...finiteValues);
    const range = maximum - minimum || 1;

    const svg = document.createElementNS(SVG_NS, "svg");
    svg.setAttribute("viewBox", "0 0 100 30");
    svg.setAttribute("preserveAspectRatio", "none");
    svg.setAttribute("role", "img");
    svg.setAttribute("aria-label", `${label} chart`);

    const points = finiteValues.map((value, index) => {
        const x = (index / (finiteValues.length - 1)) * 100;
        const y = 28 - ((value - minimum) / range) * 26;
        return `${x.toFixed(1)},${y.toFixed(1)}`;
    }).join(" ");

    const polyline = document.createElementNS(SVG_NS, "polyline");
    polyline.setAttribute("points", points);
    polyline.setAttribute("fill", "none");
    polyline.setAttribute("stroke", "currentColor");
    polyline.setAttribute("stroke-width", "2");
    polyline.setAttribute("vector-effect", "non-scaling-stroke");
    polyline.setAttribute("stroke-linecap", "round");
    polyline.setAttribute("stroke-linejoin", "round");
    svg.appendChild(polyline);
    chart.appendChild(svg);
    chart.appendChild(el(
        "span",
        "chart-range",
        `${formatMeasurement(minimum)} – ${formatMeasurement(maximum)}`
    ));
    return chart;
}

function openTaskModal(appliance) {
    const supportedTypes = (appliance.capabilities || []).filter(
        (capability) => TASK_DEFINITIONS[capability]
    );
    if (supportedTypes.length === 0) {
        return;
    }
    modalAppliance = appliance;
    taskModalSubtitle.textContent = `${appliance.name || appliance.id} (${appliance.id})`;
    taskTypeSelect.replaceChildren();
    supportedTypes.forEach((type) => {
        const option = document.createElement("option");
        option.value = type;
        option.textContent = TASK_DEFINITIONS[type].label;
        taskTypeSelect.appendChild(option);
    });
    taskTypeSelect.value = supportedTypes[0];
    taskTypeField.hidden = supportedTypes.length <= 1;
    renderTaskFields();
    taskFormError.hidden = true;
    taskFormError.textContent = "";
    taskModal.hidden = false;
    const firstInput = taskFields.querySelector("input, select");
    if (firstInput) {
        firstInput.focus();
    }
}

function closeTaskModal() {
    taskModal.hidden = true;
    modalAppliance = null;
}

function renderTaskFields() {
    const definition = TASK_DEFINITIONS[taskTypeSelect.value];
    taskFields.replaceChildren();
    definition.fields.forEach((field) => {
        const label = el("label", "form-field");
        label.appendChild(el("span", null, field.label));
        let input;
        if (field.type === "select") {
            input = document.createElement("select");
            field.options.forEach((optionValue) => {
                const option = document.createElement("option");
                option.value = optionValue;
                option.textContent = optionValue;
                input.appendChild(option);
            });
            input.value = field.value;
        } else {
            input = document.createElement("input");
            input.type = "number";
            input.min = String(field.min);
            input.max = String(field.max);
            input.step = String(field.step);
            input.value = String(field.value);
        }
        input.name = field.name;
        input.required = true;
        label.appendChild(input);
        taskFields.appendChild(label);
    });
}

async function submitTaskForm(event) {
    event.preventDefault();
    if (!modalAppliance) {
        return;
    }
    const type = taskTypeSelect.value;
    const definition = TASK_DEFINITIONS[type];
    const payload = {type};
    for (const field of definition.fields) {
        const input = taskForm.elements[field.name];
        payload[field.name] = field.type === "number" ? Number(input.value) : input.value;
    }
    try {
        await sendAction(
            `/api/appliances/${encodeURIComponent(modalAppliance.id)}/tasks`,
            "POST",
            payload
        );
        closeTaskModal();
        await refreshDashboard();
    } catch (error) {
        taskFormError.textContent = error.message;
        taskFormError.hidden = false;
    }
}

async function startTracking(applianceId) {
    await runAction(
        `/api/appliances/${encodeURIComponent(applianceId)}/tracking`,
        "POST"
    );
}

async function stopTracking(applianceId) {
    await runAction(
        `/api/appliances/${encodeURIComponent(applianceId)}/tracking/stop`,
        "POST"
    );
}

async function cancelTask(applianceId, taskId) {
    await runAction(
        `/api/appliances/${encodeURIComponent(applianceId)}/tasks/${encodeURIComponent(taskId)}/cancel`,
        "POST"
    );
}

async function runAction(url, method) {
    try {
        await sendAction(url, method);
        await refreshDashboard();
    } catch (error) {
        setConnectionStatus(`Action failed: ${error.message}`, true);
    }
}

async function sendAction(url, method, body) {
    const options = {method, cache: "no-store", headers: {}};
    if (body !== undefined) {
        options.headers["Content-Type"] = "application/json";
        options.body = JSON.stringify(body);
    }
    const response = await fetch(url, options);
    if (!response.ok) {
        let message = `HTTP ${response.status}`;
        try {
            const data = await response.json();
            if (data && data.error) {
                message = data.error;
            }
        } catch (error) {
            // Keep the HTTP status fallback when the response has no JSON error body.
        }
        throw new Error(message);
    }
    return response.json().catch(() => null);
}

function formatTaskSummary(task) {
    const parameters = task.parameters || {};
    switch (task.type) {
        case "START_AT_LEVEL":
            return `Level ${parameters.level} · ${parameters.durationMinutes} min`;
        case "BAKE_AT_TEMPERATURE":
            return `${parameters.targetTemperature} °C · ${parameters.durationMinutes} min`;
        case "START_PROGRAM":
            return `${parameters.program} · ${parameters.durationMinutes} min`;
        case "SUPER_COOL":
            return `${parameters.durationMinutes} min`;
        case "KEEP_WARM":
            return `${parameters.targetTemperature} °C · ${parameters.durationMinutes} min`;
        case "PREHEAT":
            return `${parameters.targetTemperature} °C`;
        case "DELAYED_START":
            return `Delay ${parameters.delayMinutes} min · run ${parameters.durationMinutes} min`;
        case "AUTO_SHUTOFF":
            return `Shut off after ${parameters.durationMinutes} min`;
        case "DEFROST":
            return `${parameters.durationMinutes} min`;
        case "ECO_MODE":
            return `${parameters.durationMinutes} min`;
        default:
            return "";
    }
}

function formatTaskTiming(task) {
    const schedule = formatTaskSchedule(task);
    if (task.status === "SCHEDULED") {
        return schedule ? `Waiting for controller · ${schedule}` : "Waiting for controller";
    }
    if (task.status === "RUNNING") {
        let timing = "Running";
        const started = new Date(task.startedAt);
        if (!Number.isNaN(started.getTime())) {
            const elapsedSeconds = Math.max(0, Math.floor((Date.now() - started.getTime()) / 1000));
            const totalMinutes = taskTotalMinutes(task);
            if (!totalMinutes) {
                timing = `Running for ${formatDuration(elapsedSeconds)}`;
            } else {
                const remainingSeconds = Math.max(0, totalMinutes * 60 - elapsedSeconds);
                timing = `Running · ${formatDuration(remainingSeconds)} left`;
            }
        }
        return schedule ? `${timing} · ${schedule}` : timing;
    }
    if (task.status === "FAILED") {
        return task.completedAt ? `Failed ${formatClock(task.completedAt)}` : "Failed";
    }
    if (task.status === "CANCELLED") {
        return task.completedAt ? `Cancelled ${formatClock(task.completedAt)}` : "Cancelled";
    }
    return task.completedAt ? `Completed ${formatClock(task.completedAt)}` : "Completed";
}

function formatTaskSchedule(task) {
    if (!isTaskActive(task)) {
        return "";
    }
    const parts = [];
    if (Number.isFinite(task.queuePosition)) {
        parts.push(`Queue #${task.queuePosition}`);
    }
    if (task.scheduledStartAt) {
        const label = task.status === "RUNNING" ? "Started" : "Starts";
        parts.push(`${label} ${formatClock(task.scheduledStartAt)}`);
    } else if (task.status === "SCHEDULED") {
        parts.push("start pending");
    }
    if (task.scheduledEndAt) {
        parts.push(`Ends ${formatClock(task.scheduledEndAt)}`);
    } else {
        parts.push("end pending");
    }
    return parts.join(" · ");
}

function taskTotalMinutes(task) {
    const parameters = task.parameters || {};
    if (task.type === "PREHEAT") {
        return 0;
    }
    const duration = Number(parameters.durationMinutes) || 0;
    const delay = task.type === "DELAYED_START" ? Number(parameters.delayMinutes) || 0 : 0;
    return duration + delay;
}

function isTaskActive(task) {
    return task.status === "SCHEDULED" || task.status === "RUNNING";
}

function formatDuration(totalSeconds) {
    const seconds = Math.max(0, Math.floor(totalSeconds || 0));
    const hours = Math.floor(seconds / 3600);
    const minutes = Math.floor((seconds % 3600) / 60);
    const remainder = seconds % 60;
    if (hours > 0) {
        return `${hours}h ${minutes}m`;
    }
    if (minutes > 0) {
        return `${minutes}m ${remainder}s`;
    }
    return `${remainder}s`;
}

function formatTemperature(value) {
    const formatted = formatMeasurement(value);
    return formatted === "—" ? formatted : `${formatted} °C`;
}

function formatMeasurement(value) {
    return typeof value === "number" && Number.isFinite(value)
        ? value.toFixed(1)
        : "—";
}

function formatClock(timestamp) {
    if (!timestamp) {
        return "";
    }
    const date = new Date(timestamp);
    return Number.isNaN(date.getTime()) ? "" : date.toLocaleTimeString();
}

function formatLastUpdate(timestamp) {
    if (!timestamp) {
        return "No telemetry yet";
    }
    const date = new Date(timestamp);
    return Number.isNaN(date.getTime())
        ? "No telemetry yet"
        : `Updated ${date.toLocaleTimeString()}`;
}

function createButton(text, className, onClick) {
    const button = el("button", className, text);
    button.type = "button";
    button.addEventListener("click", onClick);
    return button;
}

function setConnectionStatus(text, isError) {
    statusElement.textContent = text;
    statusElement.className = isError ? "status error" : "status";
}

function el(tag, className, text) {
    const node = document.createElement(tag);
    if (className) {
        node.className = className;
    }
    if (text !== undefined && text !== null) {
        node.textContent = String(text);
    }
    return node;
}

function openFlushModal() {
    flushFullReset.checked = false;
    flushFullResetWarning.hidden = true;
    flushError.hidden = true;
    flushError.textContent = "";
    flushConfirmButton.disabled = false;
    flushModal.hidden = false;
    flushFullReset.focus();
}

function closeFlushModal() {
    flushModal.hidden = true;
}

function syncFlushWarning() {
    flushFullResetWarning.hidden = !flushFullReset.checked;
}

async function submitFlush(event) {
    event.preventDefault();
    flushError.hidden = true;
    flushError.textContent = "";
    flushConfirmButton.disabled = true;
    try {
        const result = await sendAction(
            "/api/admin/flush",
            "POST",
            {fullReset: flushFullReset.checked}
        );
        showAdminMessage(formatFlushResult(result), false);
        closeFlushModal();
        await refreshDashboard();
    } catch (error) {
        flushError.textContent = error.message;
        flushError.hidden = false;
        flushConfirmButton.disabled = false;
    }
}

function formatFlushResult(result) {
    if (!result) {
        return "Flush complete.";
    }
    const removed = [
        `${result.appliancesRemoved || 0} appliances`,
        `${result.latestReadingsRemoved || 0} latest readings`,
        `${result.telemetryReadingsRemoved || 0} telemetry readings`,
        `${result.trackingSessionsRemoved || 0} tracking sessions`,
        `${result.tasksRemoved || 0} tasks`
    ];
    const scope = result.fullReset ? "Full reset complete" : "Flush complete";
    return `${scope}: removed ${removed.join(", ")}.`;
}

function showAdminMessage(text, isError) {
    adminMessage.textContent = text;
    adminMessage.className = isError ? "admin-message error" : "admin-message";
    adminMessage.hidden = false;
}

taskTypeSelect.addEventListener("change", renderTaskFields);
taskForm.addEventListener("submit", submitTaskForm);
taskModalClose.addEventListener("click", closeTaskModal);
taskCancelButton.addEventListener("click", closeTaskModal);
taskModal.addEventListener("click", (event) => {
    if (event.target === taskModal) {
        closeTaskModal();
    }
});
flushButton.addEventListener("click", openFlushModal);
flushModalClose.addEventListener("click", closeFlushModal);
flushCancelButton.addEventListener("click", closeFlushModal);
flushFullReset.addEventListener("change", syncFlushWarning);
flushForm.addEventListener("submit", submitFlush);
flushModal.addEventListener("click", (event) => {
    if (event.target === flushModal) {
        closeFlushModal();
    }
});
document.addEventListener("keydown", (event) => {
    if (event.key !== "Escape") {
        return;
    }
    if (!flushModal.hidden) {
        closeFlushModal();
    } else if (!taskModal.hidden) {
        closeTaskModal();
    }
});

setInterval(refreshDashboard, REFRESH_INTERVAL_MS);
refreshDashboard();
