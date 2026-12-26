// Interactive Animated SVG Donut Chart mirroring SpendingSummaryScreen.kt
import { esc, formatInr } from "./utils.js";

/**
 * Generates SVG markup for the Spending Summary donut chart.
 * Starts from top (-90°), uses each member's avatar_color_hex, supports subtle spacing,
 * tap selection highlighting, and entry scale + rotation + sweep animations while keeping center total upright.
 */
export function renderDonutChartHtml({ rows, totalPaise, selectedMemberId, animateKey }) {
  const size = 248;
  const cx = size / 2;
  const cy = size / 2;
  const radius = 92;
  const baseStroke = 28;
  const selectedStroke = 36;
  const circumference = 2 * Math.PI * radius;

  const positiveRows = rows.filter((r) => r.sharePaise > 0);
  const gapPx = positiveRows.length > 1 ? 5.5 : 0;

  let trackSvg = `<circle cx="${cx}" cy="${cy}" r="${radius}" fill="none" stroke="var(--border)" stroke-width="${baseStroke}" opacity="0.45" />`;
  let segmentsSvg = "";

  if (totalPaise > 0 && positiveRows.length > 0) {
    let cumulative = 0;
    for (const row of positiveRows) {
      const fraction = row.sharePaise / totalPaise;
      const rawLength = fraction * circumference;
      const segLength = positiveRows.length > 1 ? Math.max(2, rawLength - gapPx) : circumference;
      const offsetAngle = (cumulative / totalPaise) * 360 - 90;
      const isSelected = selectedMemberId === row.member.id;
      const hasSelection = Boolean(selectedMemberId);
      const opacity = !hasSelection || isSelected ? 1 : 0.28;
      const strokeWidth = isSelected ? selectedStroke : baseStroke;
      const dashOffset = positiveRows.length > 1 ? -gapPx / 2 : 0;

      segmentsSvg += `
        <circle
          class="donut-segment"
          data-action="select-member"
          data-member-id="${esc(row.member.id)}"
          data-full-len="${segLength.toFixed(2)}"
          cx="${cx}"
          cy="${cy}"
          r="${radius}"
          fill="none"
          stroke="${esc(row.colorHex)}"
          stroke-width="${strokeWidth}"
          stroke-linecap="${positiveRows.length > 1 ? "round" : "butt"}"
          stroke-dasharray="${segLength.toFixed(2)} ${circumference.toFixed(2)}"
          stroke-dashoffset="${dashOffset.toFixed(2)}"
          transform="rotate(${offsetAngle.toFixed(2)} ${cx} ${cy})"
          style="opacity:${opacity};"
        >
          <title>${esc(row.member.display_name)}: ${esc(formatInr(row.sharePaise))} (${row.percent}%)</title>
        </circle>
      `;
      cumulative += row.sharePaise;
    }
  }

  const activeRow = selectedMemberId ? rows.find((r) => r.member.id === selectedMemberId) : null;
  const chipHtml = activeRow
    ? `
      <div class="selected-slice-chip">
        <span class="selected-dot" style="background:${esc(activeRow.colorHex)}"></span>
        <span>${esc(activeRow.member.display_name)}: ${esc(formatInr(activeRow.sharePaise))} (${activeRow.percent}%)</span>
      </div>
    `
    : "";

  return `
    <div class="donut-wrap" data-donut-key="${esc(animateKey)}">
      <div class="donut-stage">
        <svg class="donut-svg animate-entry" viewBox="0 0 ${size} ${size}" role="img" aria-label="Member spending distribution donut chart">
          ${trackSvg}
          ${segmentsSvg}
        </svg>
        <div class="donut-center">
          <div class="donut-center-label">Total</div>
          <div class="donut-center-value">${esc(formatInr(totalPaise))}</div>
        </div>
      </div>
      ${chipHtml}
    </div>
  `;
}

/**
 * Plays a smooth sweep animation on freshly rendered donut segments.
 */
export function triggerDonutSweep(container) {
  if (!container) return;
  const circles = container.querySelectorAll(".donut-segment");
  circles.forEach((circle) => {
    const fullLen = Number(circle.getAttribute("data-full-len")) || 0;
    const totalCirc = 2 * Math.PI * 92;
    circle.style.transition = "none";
    circle.setAttribute("stroke-dasharray", `0 ${totalCirc.toFixed(2)}`);
    // Force reflow so transition animates cleanly from 0 -> target sweep
    circle.getBoundingClientRect();
    circle.style.transition =
      "stroke-dasharray 640ms cubic-bezier(0.22, 1, 0.36, 1), stroke-width 220ms cubic-bezier(0.22, 1, 0.36, 1), opacity 220ms ease";
    circle.setAttribute("stroke-dasharray", `${fullLen.toFixed(2)} ${totalCirc.toFixed(2)}`);
  });
}
