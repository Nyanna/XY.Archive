export function attachChartComparison(chart, render = (option) => chart.setOption(option, true)) {
  const host = chart.getDom();
  const zr = chart.getZr();
  const fixed = new Map(), buttons = new Map();
  let axes = [], grid;

  const line = document.createElement("div");
  line.className = "chart-level-line";
  line.hidden = true;
  host.classList.add("chart-comparison");
  host.appendChild(line);

  function clear() { line.hidden = true; }

  zr.on("mousemove", ({ offsetX, offsetY, event }) => {
    if (!grid || event?.zrByTouch || !chart.containPixel("grid", [offsetX, offsetY])) return clear();
    line.style.top = `${Math.floor(offsetY)}px`;
    line.hidden = false;
  });
  zr.on("globalout", clear);
  host.addEventListener("pointerleave", clear);
  host.addEventListener("pointerdown", clear);

  function boundsFor(index) {
    const { min, max } = axes[index];
    // A merge needs explicit nulls to remove a previously fixed bound.
    return fixed.get(index) ?? { min: min ?? null, max: max ?? null };
  }

  function labelFor(index) {
    const axis = axes[index];
    return `${axis.position === "right" ? "Right" : "Left"} Y-axis${axis.name ? ` · ${axis.name}` : ""}`;
  }

  function updateButton(button, index) {
    button.toggleAttribute("data-fixed", fixed.has(index));
    button.title = `Set range: ${labelFor(index)}${fixed.has(index) ? " (fixed)" : ""}`;
    button.setAttribute("aria-label", button.title);
  }

  function applyBounds(index, bounds) {
    if (bounds) fixed.set(index, bounds);
    else fixed.delete(index);
    chart.setOption({ yAxis: axes.map((_, i) => i === index ? boundsFor(i) : {}) });
    updateButton(buttons.get(index), index);
  }

  function editBounds(index) {
    clear();
    const dialog = document.createElement("dialog");
    dialog.className = "chart-scale-dialog";
    dialog.setAttribute("aria-label", labelFor(index));
    dialog.innerHTML = `
      <form>
        <h2></h2>
        <label>Minimum <input name="min" type="number" step="any" required autofocus></label>
        <label>Maximum <input name="max" type="number" step="any" required></label>
        <div class="chart-scale-actions">
          <button type="button" value="reset">Reset to default</button>
          <button type="button" value="cancel">Cancel</button>
          <button type="submit">Apply</button>
        </div>
      </form>`;
    dialog.querySelector("h2").textContent = labelFor(index);
    const form = dialog.querySelector("form");
    const minInput = form.elements.namedItem("min"), maxInput = form.elements.namedItem("max");
    const finder = { yAxisIndex: index };
    const endpoints = [grid.top, chart.getHeight() - grid.bottom].map((y) => chart.convertFromPixel(finder, y));
    const { min, max } = fixed.get(index) ?? { min: Math.min(...endpoints), max: Math.max(...endpoints) };
    if (Number.isFinite(min)) minInput.value = min;
    if (Number.isFinite(max)) maxInput.value = max;

    form.addEventListener("input", () => maxInput.setCustomValidity(""));
    form.addEventListener("submit", (event) => {
      event.preventDefault();
      const min = minInput.valueAsNumber, max = maxInput.valueAsNumber;
      if (!(min < max) || !Number.isFinite(max - min)) {
        maxInput.setCustomValidity("Enter a valid maximum greater than the minimum.");
        maxInput.reportValidity();
        return;
      }
      applyBounds(index, { min, max });
      dialog.close();
    });
    form.querySelector('[value="reset"]').addEventListener("click", () => {
      applyBounds(index);
      dialog.close();
    });
    form.querySelector('[value="cancel"]').addEventListener("click", () => dialog.close());
    dialog.addEventListener("close", () => dialog.remove());
    document.body.appendChild(dialog);
    dialog.showModal();
  }

  function setOption(option) {
    clear();
    axes = [].concat(option.yAxis);
    grid = option.grid;
    render({ ...option, yAxis: axes.map((axis, i) => ({ ...axis, ...fixed.get(i) })) });

    // Both viewers use a single grid with fixed pixel margins.
    line.style.left = `${grid.left}px`;
    line.style.right = `${grid.right}px`;
    axes.forEach((axis, index) => {
      if (axis.type !== "value" || axis.show === false || axis.axisLabel?.show === false) return;
      let button = buttons.get(index);
      if (!button) {
        button = document.createElement("button");
        button.type = "button";
        button.className = "chart-scale-hit";
        button.addEventListener("pointerenter", clear);
        button.addEventListener("click", () => editBounds(index));
        buttons.set(index, button);
        host.appendChild(button);
      }
      const side = axis.position === "right" ? "right" : "left";
      Object.assign(button.style, {
        left: side === "left" ? "0" : "auto",
        right: side === "right" ? "0" : "auto",
        width: `${grid[side]}px`,
        top: `${Math.max(0, grid.top - 8)}px`,
        bottom: `${Math.max(0, grid.bottom - 8)}px`,
      });
      updateButton(button, index);
    });
  }

  return { clear, setOption };
}
