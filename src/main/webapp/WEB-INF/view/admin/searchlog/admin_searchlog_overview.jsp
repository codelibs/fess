<%@page pageEncoding="UTF-8" contentType="text/html; charset=UTF-8"%>
<c:set var="trend" value="${report.charts['trend']}"/>
<c:set var="trendNoData" value="${empty trend.x or trend['empty']}"/>
<div class="card">
    <div class="card-header">
        <h2 class="card-title"><la:message key="labels.searchlog_chart_trend"/></h2>
        <div class="card-tools">
            <c:if test="${not trendNoData}">
                <div class="btn-group btn-group-sm" role="group">
                    <c:forEach var="s" items="${trend.series}" varStatus="st">
                        <button type="button" class="btn btn-outline-secondary ${st.first ? 'active' : ''}"
                                data-chart-target="trend" data-series="${f:h(s.key)}"><la:message
                                key="labels.searchlog_metric_${s.key}"/></button>
                    </c:forEach>
                </div>
            </c:if>
            <c:set var="item" value="trend" scope="request"/>
            <jsp:include page="/WEB-INF/view/admin/searchlog/admin_searchlog_csvlink.jsp"/>
        </div>
    </div>
    <div class="card-body">
        <c:choose>
            <c:when test="${trendNoData}">
                <p class="searchlog-no-data text-muted"><la:message key="labels.searchlog_no_data"/></p>
            </c:when>
            <c:otherwise>
                <div class="searchlog-chart" data-chart="trend"></div>
            </c:otherwise>
        </c:choose>
    </div>
</div>
<div class="row">
    <c:forEach var="tableName" items="topQueries,zeroHitQueries">
        <div class="col-lg-6">
            <div class="card">
                <div class="card-header">
                    <h2 class="card-title"><la:message key="labels.searchlog_table_${tableName}"/></h2>
                    <div class="card-tools">
                        <c:set var="item" value="${tableName}" scope="request"/>
                        <jsp:include page="/WEB-INF/view/admin/searchlog/admin_searchlog_csvlink.jsp"/>
                    </div>
                </div>
                <div class="card-body p-0">
                    <table class="table table-sm table-hover mb-0">
                        <thead>
                        <tr>
                            <th class="searchlog-rank">#</th>
                            <th><la:message key="labels.searchlog_col_word"/></th>
                            <th><la:message key="labels.searchlog_count"/></th>
                        </tr>
                        </thead>
                        <tbody>
                        <c:forEach var="row" items="${report.tables[tableName]}" varStatus="st">
                            <tr>
                                <td class="searchlog-rank">${st.count}</td>
                                <td class="text-break"><a href="${tableName == 'zeroHitQueries' ? zeroHitWordLink : searchWordLink}${f:u(row.word)}"><c:if test="${empty row.word}"><la:message key="labels.searchlog_empty_word"/></c:if>${f:h(row.word)}</a></td>
                                <td class="searchlog-bar-cell">
                                    <div class="searchlog-bar" style="width:${row.bar}%"></div>
                                    <span><fmt:formatNumber value="${row.count}"/></span></td>
                            </tr>
                        </c:forEach>
                        <c:if test="${empty report.tables[tableName]}">
                            <tr>
                                <td colspan="3" class="searchlog-no-data text-muted"><la:message
                                        key="labels.searchlog_no_data"/></td>
                            </tr>
                        </c:if>
                        </tbody>
                    </table>
                </div>
            </div>
        </div>
    </c:forEach>
</div>
