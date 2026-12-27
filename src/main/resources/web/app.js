const REFRESH_INTERVAL_MS = 2000;
const MAX_CHART_POINTS = 24;
const SVG_NS = "http://www.w3.org/2000/svg";

const grid = document.getElementById("appliance-grid");
const emptyState = document.getElementById("empty-state");
const statusElement = document.getElementById("connection-status");

let refreshInProgress = false;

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
        const histories = await Promise.all(
            appliances.map((appliance) => fetchHistory(appliance.id))
        );
        renderAppliances(appliances, histories);
        setConnectionStatus(`Live · updated ${new Date().toLocaleTimeString()}`, false);
    } catch (error) {
        setConnectionStatus(`Connection error: ${error.message}`, true);
    } finally {
        refreshInProgress = false;
    }
}

async function fetchHistory(applianceId) {
    try {
        const response = await fetch(
            `/api/appliances/${encodeURIComponent(applianceId)}/telemetry`,
            {cache: "no-store"}
        );
        if (!response.ok) {
            return [];
        }
        const readings = await response.json();
        return Array.isArray(readings) ? readings : [];
    } catch (error) {
        return [];
    }
}

function renderAppliances(appliances, histories) {
    grid.replaceChildren();
    emptyState.hidden = appliances.length > 0;
    appliances.forEach((appliance, index) => {
        grid.appendChild(createApplianceCard(appliance, histories[index] || []));
    });
}

function createApplianceCard(appliance, history) {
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

    const footer = el("div", "card-footer");
    const readingCount = history.length === 1 ? "1 reading recorded" : `${history.length} readings recorded`;
    footer.appendChild(el("span", null, readingCount));
    footer.appendChild(el("span", null, formatLastUpdate(latest?.timestamp)));
    card.appendChild(footer);

    return card;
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

function formatMeasurement(value) {
    return typeof value === "number" && Number.isFinite(value)
        ? value.toFixed(1)
        : "—";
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

setInterval(refreshDashboard, REFRESH_INTERVAL_MS);
refreshDashboard();
