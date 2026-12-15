export function lineHover(width) {
  return {
    triggerLineEvent: true,
    emphasis: { disabled: true, lineStyle: { width: Math.max(width, 1) + 2 } },
  };
}
export function attachSeriesHover(chart) {
  const host = chart.getDom();
  const weights = new Map(), buttons = new Map();
  const legends = [];
  let active;

  function clear(source) {
    if (!active || (source && source !== active.source)) return;
    const { name, highlighted } = active;
    active = undefined;
    host.style.removeProperty(weights.get(name));
    if (highlighted) chart.dispatchAction({ type: "downplay", seriesName: name });
  }

  function enter(name, source) {
    if (!weights.has(name) || (active?.name === name && active.source === source)) return;
    clear();
    const highlighted = buttons.get(name)?.getAttribute("aria-pressed") !== "false";
    active = { name, source, highlighted };
    host.style.setProperty(weights.get(name), "700");
    if (highlighted) chart.dispatchAction({ type: "highlight", seriesName: name, notBlur: true });
  }

  function lineName(params) {
    // ECharts 5.6 gives the line and its filled area identical series event data.
    if (params.componentType === "series" && params.seriesType === "line" &&
        (params.event?.target?.type === "ec-polyline" || params.dataIndex != null)) {
      return params.seriesName;
    }
  }

  chart.on("mouseover", (params) => {
    if (!params.event?.event?.zrByTouch) enter(lineName(params), "line");
  });
  chart.on("mouseout", (params) => {
    if (active?.name === lineName(params)) clear("line");
  });
  chart.getZr().on("globalout", () => clear("line"));
  chart.on("datazoom", () => clear());
  host.addEventListener("pointerleave", () => clear());
  window.addEventListener("blur", () => clear());

  function updateSelection() {
    const selected = Object.assign({}, ...(chart.getOption().legend || []).map((lg) => lg.selected));
    buttons.forEach((button, name) => button.setAttribute("aria-pressed", String(selected[name] !== false)));
  }

  function setOption(option) {
    clear();
    legends.splice(0).forEach((legend) => legend.remove());
    weights.clear();
    buttons.clear();
    const colors = new Map();
    option.series.forEach((series, i) => {
      if (series.triggerLineEvent) weights.set(series.name, `--series-hover-${i}`);
      colors.set(series.name, series.itemStyle?.color);
    });
    // ECharts dispatches highlights for axis pointers, including programmatic showTip.
    chart.setOption({
      ...option,
      axisPointer: { ...option.axisPointer, triggerEmphasis: false },
      legend: option.legend?.map((legend) => ({ ...legend, show: false })),
    }, true);

    for (const legend of option.legend || []) {
      const group = document.createElement("div");
      group.className = "chart-legend " + (legend.right == null ? "chart-legend-left" : "chart-legend-right");
      group.addEventListener("pointerdown", (event) => event.stopPropagation());
      for (const name of legend.data) {
        const button = document.createElement("button");
        button.type = "button";
        button.dataset.series = name;
        button.style.setProperty("--series-color", colors.get(name) || "#8b949e");
        const text = document.createElement("span");
        text.textContent = name;
        if (weights.has(name)) text.style.fontWeight = `var(${weights.get(name)}, 400)`;
        button.appendChild(text);
        button.addEventListener("pointerenter", (event) => {
          if (event.pointerType !== "touch") enter(name, "legend");
        });
        button.addEventListener("pointerleave", () => clear("legend"));
        button.addEventListener("click", () => {
          const hovered = active?.source === "legend" && active.name === name;
          clear();
          chart.dispatchAction({ type: "legendToggleSelect", name });
          updateSelection();
          if (hovered) enter(name, "legend");
        });
        buttons.set(name, button);
        group.appendChild(button);
      }
      legends.push(group);
      host.appendChild(group);
    }
    if (buttons.size) updateSelection();
  }

  function label(name) {
    const text = echarts.format.encodeHTML(name);
    const weight = weights.get(name);
    return weight ? `<span style="font-weight:var(${weight}, 400)">${text}</span>` : text;
  }

  return { clear, setOption, label };
}
export function pointTooltip(hover, formatValue = echarts.format.addCommas) {
  const escape = echarts.format.encodeHTML;
  return (params) => {
    if (!params?.length) return "";
    const title = escape(String(params[0].axisValueLabel ?? ""));
    return [title, ...params.map((item) => {
      const value = Array.isArray(item.value) ? item.value[1] : item.value;
      return item.marker + hover.label(item.seriesName) + " &nbsp; " +
        `<b>${escape(String(formatValue(value)))}</b>`;
    })].join("<br>");
  };
}