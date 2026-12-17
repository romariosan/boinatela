package br.com.appcompregado.web.dto;

import java.util.List;

public record AnalyticsDashboardResponse(
        long totalPageviews,
        long uniqueVisitors,
        List<PontoSerie> timeSeries,
        List<ContagemItem> topPages,
        List<ContagemItem> topSources,
        DeviceBreakdown deviceBreakdown) {

    public record PontoSerie(String label, long pageviews, long uniqueVisitors) {}

    public record ContagemItem(String label, long count) {}

    public record DeviceBreakdown(long mobile, long desktop) {}
}
