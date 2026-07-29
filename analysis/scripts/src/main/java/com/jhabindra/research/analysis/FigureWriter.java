package com.jhabindra.research.analysis;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

final class FigureWriter {
    private static final String[] PALETTE = {
            "#1b9e77", "#d95f02", "#7570b3", "#e7298a", "#66a61e",
            "#e6ab02", "#a6761d", "#666666"
    };

    List<String> writeFigures(ExperimentDataset data, AnalysisConfig config, Path figuresDir) {
        try {
            Files.createDirectories(figuresDir);
        } catch (IOException e) {
            throw new DataValidationException("Unable to create figures directory: " + figuresDir, e);
        }
        List<String> names = new ArrayList<>();
        names.add(writeLatencyHistogram(data.requests(), config.histogramBins(), figuresDir.resolve("latency_histogram.svg")));
        names.add(writeLatencyBoxplot(data.requests(), figuresDir.resolve("latency_boxplot.svg")));
        names.add(writeScenarioComparison(data.scenarios(), figuresDir.resolve("scenario_comparison.svg")));
        names.add(writeRetryAmplification(data.scenarios(), figuresDir.resolve("retry_amplification.svg")));
        names.add(writeFailureDistribution(data.requests(), data.failures(), figuresDir.resolve("failure_distribution.svg")));
        names.add(writeRequestThroughput(data.requests(), figuresDir.resolve("request_throughput.svg")));
        names.add(writeTimeline(data, figuresDir.resolve("scenario_execution_timeline.svg")));
        names.add(writeIterationComparison(data.requests(), figuresDir.resolve("iteration_comparison.svg")));
        return List.copyOf(names);
    }

    private String writeLatencyHistogram(List<RequestRecord> requests, int configuredBins, Path path) {
        List<Long> values = requests.stream().map(RequestRecord::latencyMs).sorted().toList();
        int width = 1200;
        int height = 720;
        Svg svg = new Svg(width, height, "Latency Histogram");
        chartTitle(svg, "Latency Histogram", "All measured request observations");
        if (values.isEmpty()) {
            empty(svg, width, height);
            write(path, svg.end());
            return path.getFileName().toString();
        }

        long min = values.get(0);
        long max = values.get(values.size() - 1);
        int bins = Math.max(1, configuredBins);
        long[] counts = new long[bins];
        double range = Math.max(1.0, max - min);
        for (long value : values) {
            int bin = (int) Math.floor(((value - min) / range) * bins);
            counts[Math.min(bins - 1, bin)]++;
        }
        long maxCount = 1;
        for (long count : counts) {
            maxCount = Math.max(maxCount, count);
        }

        double left = 90;
        double right = 40;
        double top = 90;
        double bottom = 90;
        double plotWidth = width - left - right;
        double plotHeight = height - top - bottom;
        axes(svg, left, top, plotWidth, plotHeight);
        grid(svg, left, top, plotWidth, plotHeight, maxCount);
        double barWidth = plotWidth / bins;
        for (int i = 0; i < bins; i++) {
            double barHeight = (counts[i] / (double) maxCount) * plotHeight;
            svg.rect(left + i * barWidth + 1, top + plotHeight - barHeight,
                    Math.max(1, barWidth - 2), barHeight, PALETTE[0], "none");
        }
        svg.text(left, height - 45, Formatters.integer(min) + " ms", 13, "#222", "middle", "");
        svg.text(left + plotWidth / 2, height - 45,
                Formatters.integer(Math.round((min + max) / 2.0)) + " ms", 13, "#222", "middle", "");
        svg.text(left + plotWidth, height - 45, Formatters.integer(max) + " ms", 13, "#222", "middle", "");
        svg.text(20, top + plotHeight / 2, "Request count", 13, "#222", "middle",
                " transform=\"rotate(-90 20 " + number(top + plotHeight / 2) + ")\"");
        svg.text(left + plotWidth / 2, height - 18, "Latency (ms)", 13, "#222", "middle", "");
        write(path, svg.end());
        return path.getFileName().toString();
    }

    private String writeLatencyBoxplot(List<RequestRecord> requests, Path path) {
        Map<String, List<Long>> grouped = requests.stream()
                .collect(Collectors.groupingBy(RequestRecord::scenarioId, TreeMap::new,
                        Collectors.mapping(RequestRecord::latencyMs, Collectors.toList())));
        List<Box> boxes = grouped.entrySet().stream()
                .map(entry -> new Box(entry.getKey(), Stats.summarizeLongs(entry.getValue())))
                .sorted(Comparator.comparing((Box box) -> valueOrZero(box.stats().median()))
                        .thenComparing(Box::label))
                .toList();
        int width = 1400;
        int rowHeight = 24;
        int height = Math.max(520, 150 + boxes.size() * rowHeight);
        Svg svg = new Svg(width, height, "Latency Boxplot");
        chartTitle(svg, "Latency Boxplot", "Per-scenario latency distributions");
        if (boxes.isEmpty()) {
            empty(svg, width, height);
            write(path, svg.end());
            return path.getFileName().toString();
        }
        long max = boxes.stream()
                .map(Box::stats)
                .map(StatSummary::max)
                .filter(value -> value != null)
                .max(Long::compareTo)
                .orElse(1L);
        double left = 340;
        double right = 110;
        double top = 95;
        double plotWidth = width - left - right;
        double axisY = height - 55;
        svg.line(left, axisY, left + plotWidth, axisY, "#333", 1);
        axisTicks(svg, left, top, plotWidth, axisY - top, max, " ms");
        for (int i = 0; i < boxes.size(); i++) {
            Box box = boxes.get(i);
            double y = top + i * rowHeight;
            StatSummary stats = box.stats();
            svg.text(left - 12, y + 15, box.label(), 11, "#222", "end", "");
            double xMin = left + scale(stats.min(), max) * plotWidth;
            double xQ1 = left + scale(stats.q1(), max) * plotWidth;
            double xMedian = left + scale(stats.median(), max) * plotWidth;
            double xQ3 = left + scale(stats.q3(), max) * plotWidth;
            double xMax = left + scale(stats.max(), max) * plotWidth;
            svg.line(xMin, y + 12, xMax, y + 12, "#555", 1);
            svg.line(xMin, y + 7, xMin, y + 17, "#555", 1);
            svg.line(xMax, y + 7, xMax, y + 17, "#555", 1);
            svg.rect(xQ1, y + 5, Math.max(1, xQ3 - xQ1), 14, PALETTE[i % PALETTE.length], "#333");
            svg.line(xMedian, y + 4, xMedian, y + 20, "#111", 2);
        }
        svg.text(left + plotWidth / 2, height - 18, "Latency (ms)", 13, "#222", "middle", "");
        write(path, svg.end());
        return path.getFileName().toString();
    }

    private String writeScenarioComparison(List<ScenarioSummaryRecord> scenarios, Path path) {
        List<Bar> bars = scenarios.stream()
                .filter(scenario -> scenario.totalRequests() > 0)
                .map(scenario -> new Bar(scenario.scenarioId(), scenario.meanLatencyMs(), " ms"))
                .sorted(Comparator.comparing(Bar::value).reversed().thenComparing(Bar::label))
                .toList();
        writeHorizontalBars(path, "Scenario Comparison", "Mean latency by scenario", "Mean latency (ms)", bars);
        return path.getFileName().toString();
    }

    private String writeRetryAmplification(List<ScenarioSummaryRecord> scenarios, Path path) {
        List<Bar> bars = scenarios.stream()
                .filter(scenario -> scenario.retryAmplificationFactor() != null)
                .map(scenario -> new Bar(scenario.scenarioId(), scenario.retryAmplificationFactor(), "x"))
                .sorted(Comparator.comparing(Bar::value).reversed().thenComparing(Bar::label))
                .toList();
        writeHorizontalBars(path, "Retry Amplification", "Observed fraud calls per request", "Amplification factor", bars);
        return path.getFileName().toString();
    }

    private String writeFailureDistribution(List<RequestRecord> requests, List<FailureRecord> failures, Path path) {
        Map<String, Long> counts = new TreeMap<>();
        for (RequestRecord request : requests) {
            if (request.errorType() != null) {
                counts.merge(request.errorType(), 1L, Long::sum);
            } else if (!request.success() || request.httpStatus() == 0 || request.httpStatus() >= 400) {
                counts.merge("HTTP_" + request.httpStatus(), 1L, Long::sum);
            }
        }
        for (FailureRecord failure : failures) {
            counts.merge(failure.errorType(), 1L, Long::sum);
        }
        List<Bar> bars = counts.entrySet().stream()
                .map(entry -> new Bar(entry.getKey(), entry.getValue(), ""))
                .sorted(Comparator.comparing(Bar::value).reversed().thenComparing(Bar::label))
                .toList();
        if (bars.isEmpty()) {
            bars = List.of(new Bar("No failures", 0.0, ""));
        }
        writeHorizontalBars(path, "Failure Distribution", "Failure and error categories", "Count", bars);
        return path.getFileName().toString();
    }

    private String writeRequestThroughput(List<RequestRecord> requests, Path path) {
        List<Bar> bars = TableBuilder.throughputByScenario(requests).entrySet().stream()
                .map(entry -> new Bar(entry.getKey(), entry.getValue(), " req/s"))
                .sorted(Comparator.comparing(Bar::value).reversed().thenComparing(Bar::label))
                .toList();
        writeHorizontalBars(path, "Request Throughput", "Measured requests per second by scenario", "Requests per second", bars);
        return path.getFileName().toString();
    }

    private String writeTimeline(ExperimentDataset data, Path path) {
        Map<String, List<RequestRecord>> requestsByScenario = data.requests().stream()
                .collect(Collectors.groupingBy(RequestRecord::scenarioId, TreeMap::new, Collectors.toList()));
        Map<String, List<FailureRecord>> failuresByScenario = data.failures().stream()
                .collect(Collectors.groupingBy(FailureRecord::scenarioId, TreeMap::new, Collectors.toList()));

        List<TimelineItem> items = new ArrayList<>();
        for (ScenarioSummaryRecord scenario : data.scenarios()) {
            List<RequestRecord> requests = requestsByScenario.getOrDefault(scenario.scenarioId(), List.of());
            if (!requests.isEmpty()) {
                Instant start = requests.stream().map(RequestRecord::startTime).min(Instant::compareTo).orElseThrow();
                Instant end = requests.stream().map(RequestRecord::endTime).max(Instant::compareTo).orElseThrow();
                items.add(new TimelineItem(scenario.scenarioId(), start, end, scenario.scenarioStatus()));
                continue;
            }
            List<FailureRecord> failures = failuresByScenario.getOrDefault(scenario.scenarioId(), List.of());
            if (!failures.isEmpty()) {
                Instant timestamp = failures.stream().map(FailureRecord::timestamp).min(Instant::compareTo).orElseThrow();
                items.add(new TimelineItem(scenario.scenarioId(), timestamp, timestamp, scenario.scenarioStatus()));
            }
        }
        items.sort(Comparator.comparing(TimelineItem::start).thenComparing(TimelineItem::label));

        int width = 1400;
        int rowHeight = 24;
        int height = Math.max(520, 155 + items.size() * rowHeight);
        Svg svg = new Svg(width, height, "Scenario Execution Timeline");
        chartTitle(svg, "Scenario Execution Timeline", "Request window or skip/failure timestamp by scenario");
        if (items.isEmpty()) {
            empty(svg, width, height);
            write(path, svg.end());
            return path.getFileName().toString();
        }
        Instant start = items.stream().map(TimelineItem::start).min(Instant::compareTo).orElse(data.metadata().startedAt());
        Instant end = items.stream().map(TimelineItem::end).max(Instant::compareTo).orElse(data.metadata().completedAt());
        if (!end.isAfter(start)) {
            end = start.plusSeconds(1);
        }
        double totalMillis = Math.max(1.0, Duration.between(start, end).toMillis());
        double left = 340;
        double top = 95;
        double plotWidth = width - left - 70;
        double axisY = height - 55;
        svg.line(left, axisY, left + plotWidth, axisY, "#333", 1);
        for (int i = 0; i <= 4; i++) {
            double x = left + plotWidth * i / 4.0;
            svg.line(x, top, x, axisY, "#e0e0e0", 1);
            long seconds = Math.round((totalMillis / 1000.0) * i / 4.0);
            svg.text(x, axisY + 20, seconds + "s", 12, "#333", "middle", "");
        }
        for (int i = 0; i < items.size(); i++) {
            TimelineItem item = items.get(i);
            double y = top + i * rowHeight;
            double x1 = left + Duration.between(start, item.start()).toMillis() / totalMillis * plotWidth;
            double x2 = left + Duration.between(start, item.end()).toMillis() / totalMillis * plotWidth;
            svg.text(left - 12, y + 15, item.label(), 11, "#222", "end", "");
            String color = statusColor(item.status());
            if (Math.abs(x2 - x1) < 2) {
                svg.rect(x1 - 3, y + 6, 6, 12, color, "#333");
            } else {
                svg.rect(x1, y + 6, Math.max(2, x2 - x1), 12, color, "#333");
            }
        }
        svg.text(left + plotWidth / 2, height - 18, "Elapsed time from first scenario event", 13, "#222", "middle", "");
        write(path, svg.end());
        return path.getFileName().toString();
    }

    private String writeIterationComparison(List<RequestRecord> requests, Path path) {
        Map<Integer, List<RequestRecord>> byIteration = requests.stream()
                .collect(Collectors.groupingBy(RequestRecord::iteration, TreeMap::new, Collectors.toList()));
        List<IterationPoint> points = new ArrayList<>();
        byIteration.forEach((iteration, records) -> {
            StatSummary stats = Stats.summarizeLongs(records.stream().map(RequestRecord::latencyMs).toList());
            points.add(new IterationPoint(iteration, stats.mean(), stats.p95()));
        });
        int width = 1200;
        int height = 650;
        Svg svg = new Svg(width, height, "Iteration Comparison");
        chartTitle(svg, "Iteration Comparison", "Mean and p95 latency by measured iteration");
        if (points.isEmpty()) {
            empty(svg, width, height);
            write(path, svg.end());
            return path.getFileName().toString();
        }
        double left = 90;
        double top = 90;
        double plotWidth = width - left - 60;
        double plotHeight = height - top - 100;
        double max = points.stream()
                .flatMap(point -> List.of(point.meanLatencyMs(), point.p95LatencyMs()).stream())
                .filter(value -> value != null)
                .mapToDouble(Double::doubleValue)
                .max()
                .orElse(1.0);
        axes(svg, left, top, plotWidth, plotHeight);
        axisTicks(svg, left, top, plotWidth, plotHeight, max, " ms");
        drawLine(svg, points, left, top, plotWidth, plotHeight, max, true, PALETTE[0]);
        drawLine(svg, points, left, top, plotWidth, plotHeight, max, false, PALETTE[2]);
        svg.rect(width - 230, top + 5, 14, 14, PALETTE[0], "none");
        svg.text(width - 208, top + 17, "Mean latency", 13, "#222", "start", "");
        svg.rect(width - 230, top + 28, 14, 14, PALETTE[2], "none");
        svg.text(width - 208, top + 40, "p95 latency", 13, "#222", "start", "");
        svg.text(left + plotWidth / 2, height - 18, "Iteration", 13, "#222", "middle", "");
        svg.text(20, top + plotHeight / 2, "Latency (ms)", 13, "#222", "middle",
                " transform=\"rotate(-90 20 " + number(top + plotHeight / 2) + ")\"");
        write(path, svg.end());
        return path.getFileName().toString();
    }

    private void writeHorizontalBars(Path path, String title, String subtitle, String xLabel, List<Bar> bars) {
        int width = 1400;
        int rowHeight = 24;
        int height = Math.max(520, 155 + bars.size() * rowHeight);
        Svg svg = new Svg(width, height, title);
        chartTitle(svg, title, subtitle);
        if (bars.isEmpty()) {
            empty(svg, width, height);
            write(path, svg.end());
            return;
        }
        double left = 350;
        double right = 130;
        double top = 95;
        double plotWidth = width - left - right;
        double axisY = height - 55;
        double max = bars.stream().mapToDouble(Bar::value).max().orElse(1.0);
        if (max <= 0.0) {
            max = 1.0;
        }
        svg.line(left, axisY, left + plotWidth, axisY, "#333", 1);
        axisTicks(svg, left, top, plotWidth, axisY - top, max, "");
        for (int i = 0; i < bars.size(); i++) {
            Bar bar = bars.get(i);
            double y = top + i * rowHeight;
            double barWidth = (bar.value() / max) * plotWidth;
            svg.text(left - 12, y + 15, bar.label(), 11, "#222", "end", "");
            svg.rect(left, y + 5, Math.max(0, barWidth), 14, PALETTE[i % PALETTE.length], "none");
            svg.text(left + barWidth + 6, y + 16,
                    Formatters.decimal(bar.value()) + bar.suffix(), 11, "#222", "start", "");
        }
        svg.text(left + plotWidth / 2, height - 18, xLabel, 13, "#222", "middle", "");
        write(path, svg.end());
    }

    private void drawLine(
            Svg svg,
            List<IterationPoint> points,
            double left,
            double top,
            double plotWidth,
            double plotHeight,
            double max,
            boolean mean,
            String color) {
        List<String> coordinates = new ArrayList<>();
        for (int i = 0; i < points.size(); i++) {
            IterationPoint point = points.get(i);
            Double value = mean ? point.meanLatencyMs() : point.p95LatencyMs();
            if (value == null) {
                continue;
            }
            double x = points.size() == 1 ? left + plotWidth / 2 : left + (plotWidth * i / (points.size() - 1));
            double y = top + plotHeight - (value / max) * plotHeight;
            coordinates.add(number(x) + "," + number(y));
            svg.circle(x, y, 4, color);
            svg.text(x, top + plotHeight + 22, Formatters.integer(point.iteration()), 12, "#333", "middle", "");
        }
        if (coordinates.size() > 1) {
            svg.raw("<polyline points=\"" + String.join(" ", coordinates)
                    + "\" fill=\"none\" stroke=\"" + color + "\" stroke-width=\"2\" />\n");
        }
    }

    private void axes(Svg svg, double left, double top, double width, double height) {
        svg.line(left, top, left, top + height, "#333", 1);
        svg.line(left, top + height, left + width, top + height, "#333", 1);
    }

    private void grid(Svg svg, double left, double top, double width, double height, long max) {
        for (int i = 1; i <= 4; i++) {
            double y = top + height - height * i / 4.0;
            svg.line(left, y, left + width, y, "#e0e0e0", 1);
            svg.text(left - 10, y + 4, Formatters.integer(Math.round(max * i / 4.0)), 12, "#333", "end", "");
        }
    }

    private void axisTicks(Svg svg, double left, double top, double width, double height, double max, String suffix) {
        for (int i = 0; i <= 4; i++) {
            double x = left + width * i / 4.0;
            svg.line(x, top, x, top + height, "#e0e0e0", 1);
            svg.text(x, top + height + 20, Formatters.decimal(max * i / 4.0) + suffix, 12, "#333", "middle", "");
        }
    }

    private double scale(Number value, double max) {
        if (value == null || max <= 0.0) {
            return 0.0;
        }
        return value.doubleValue() / max;
    }

    private double valueOrZero(Double value) {
        return value == null ? 0.0 : value;
    }

    private String statusColor(String status) {
        if ("PASSED".equalsIgnoreCase(status)) {
            return "#1b9e77";
        }
        if ("SKIPPED".equalsIgnoreCase(status)) {
            return "#e6ab02";
        }
        if ("FAILED".equalsIgnoreCase(status)) {
            return "#d95f02";
        }
        return "#7570b3";
    }

    private void chartTitle(Svg svg, String title, String subtitle) {
        svg.text(30, 40, title, 22, "#111", "start", " font-weight=\"700\"");
        svg.text(30, 65, subtitle, 13, "#555", "start", "");
    }

    private void empty(Svg svg, int width, int height) {
        svg.text(width / 2.0, height / 2.0, "No measured observations available", 16, "#555", "middle", "");
    }

    private void write(Path path, String svg) {
        try {
            Files.writeString(path, svg, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new DataValidationException("Unable to write figure: " + path, e);
        }
    }

    private static String escape(String text) {
        return Formatters.text(text)
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;");
    }

    private static String number(double value) {
        BigDecimal decimal = BigDecimal.valueOf(value).setScale(3, RoundingMode.HALF_UP).stripTrailingZeros();
        return decimal.toPlainString();
    }

    private record Bar(String label, double value, String suffix) {
    }

    private record Box(String label, StatSummary stats) {
    }

    private record TimelineItem(String label, Instant start, Instant end, String status) {
    }

    private record IterationPoint(int iteration, Double meanLatencyMs, Double p95LatencyMs) {
    }

    private static final class Svg {
        private final StringBuilder builder = new StringBuilder();

        private Svg(int width, int height, String title) {
            builder.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
            builder.append("<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"")
                    .append(width)
                    .append("\" height=\"")
                    .append(height)
                    .append("\" viewBox=\"0 0 ")
                    .append(width)
                    .append(' ')
                    .append(height)
                    .append("\" role=\"img\" aria-label=\"")
                    .append(escape(title))
                    .append("\">\n");
            builder.append("<rect width=\"100%\" height=\"100%\" fill=\"#ffffff\" />\n");
            builder.append("<style>text{font-family:Arial,Helvetica,sans-serif;letter-spacing:0}</style>\n");
        }

        void rect(double x, double y, double width, double height, String fill, String stroke) {
            builder.append("<rect x=\"").append(number(x))
                    .append("\" y=\"").append(number(y))
                    .append("\" width=\"").append(number(width))
                    .append("\" height=\"").append(number(height))
                    .append("\" fill=\"").append(fill)
                    .append("\" stroke=\"").append(stroke)
                    .append("\" />\n");
        }

        void line(double x1, double y1, double x2, double y2, String stroke, double width) {
            builder.append("<line x1=\"").append(number(x1))
                    .append("\" y1=\"").append(number(y1))
                    .append("\" x2=\"").append(number(x2))
                    .append("\" y2=\"").append(number(y2))
                    .append("\" stroke=\"").append(stroke)
                    .append("\" stroke-width=\"").append(number(width))
                    .append("\" />\n");
        }

        void circle(double x, double y, double radius, String fill) {
            builder.append("<circle cx=\"").append(number(x))
                    .append("\" cy=\"").append(number(y))
                    .append("\" r=\"").append(number(radius))
                    .append("\" fill=\"").append(fill)
                    .append("\" />\n");
        }

        void text(
                double x,
                double y,
                String text,
                int size,
                String fill,
                String anchor,
                String extraAttributes) {
            builder.append("<text x=\"").append(number(x))
                    .append("\" y=\"").append(number(y))
                    .append("\" font-size=\"").append(size)
                    .append("\" fill=\"").append(fill)
                    .append("\" text-anchor=\"").append(anchor)
                    .append('"')
                    .append(extraAttributes)
                    .append('>')
                    .append(escape(text))
                    .append("</text>\n");
        }

        void raw(String value) {
            builder.append(value);
        }

        String end() {
            builder.append("</svg>\n");
            return builder.toString();
        }
    }
}
