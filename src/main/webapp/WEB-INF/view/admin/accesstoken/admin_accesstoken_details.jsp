<%@page pageEncoding="UTF-8" contentType="text/html; charset=UTF-8"%><!DOCTYPE html>
${fe:html(true)}
<head>
    <meta charset="UTF-8">
    <title><la:message key="labels.admin_brand_title"/> | <la:message
            key="labels.access_token_configuration"/></title>
    <jsp:include page="/WEB-INF/view/common/admin/head.jsp"></jsp:include>
</head>
<body class="hold-transition sidebar-mini">
<div class="wrapper">
    <jsp:include page="/WEB-INF/view/common/admin/header.jsp"></jsp:include>
    <jsp:include page="/WEB-INF/view/common/admin/sidebar.jsp">
        <jsp:param name="menuCategoryType" value="system"/>
        <jsp:param name="menuType" value="accessToken"/>
    </jsp:include>
    <main id="mainContent" class="content-wrapper">
        <div class="content-header">
            <div class="container-fluid">
                <div class="row mb-2">
                    <div class="col-sm-6">
                        <h1>
                            <la:message key="labels.access_token_title_details"/>
                        </h1>
                    </div>
                    <div class="col-sm-6">
                        <jsp:include page="/WEB-INF/view/common/admin/crud/breadcrumb.jsp"></jsp:include>
                    </div>
                </div>
            </div>
        </div>
        <section class="content">
            <la:form action="/admin/accesstoken/">
                <la:hidden property="crudMode"/>
                <c:if test="${crudMode==2 || crudMode==3 || crudMode==4}">
                    <la:hidden property="id"/>
                    <la:hidden property="versionNo"/>
                </c:if>
                <la:hidden property="createdBy"/>
                <la:hidden property="createdTime"/>
                <div class="row">
                    <div class="col-md-12">
                        <div
                                class="card card-outline <c:if test="${crudMode == 1 || crudMode == 2}">card-success</c:if><c:if test="${crudMode == 3}">card-danger</c:if><c:if test="${crudMode == 4}">card-primary</c:if>">
                                <%-- Card Header --%>
                            <div class="card-header">
                                <jsp:include page="/WEB-INF/view/common/admin/crud/header.jsp"></jsp:include>
                            </div>
                                <%-- Card Body --%>
                            <div class="card-body">
                                    <%-- Message --%>
                                <div>
                                    <la:info id="msg" message="true">
                                        <div class="alert alert-success" role="status">${msg}</div>
                                    </la:info>
                                    <la:errors/>
                                </div>
                                    <%-- Form Fields --%>
                                <table class="table table-bordered" aria-label="<la:message key="labels.access_token_details" />">
                                    <tbody>
                                    <tr>
                                        <th style="width: 25%"><la:message
                                                key="labels.access_token_name"/></th>
                                        <td>${f:h(name)}<la:hidden property="name"/></td>
                                    </tr>
                                    <c:if test="${editable}">
                                        <tr>
                                            <th><la:message
                                                    key="labels.access_token_token"/></th>
                                            <td>
                                                <span class="secret-value" data-secret="${f:h(token)}">
                                                    <code class="secret-text" aria-hidden="true">&bull;&bull;&bull;&bull;&bull;&bull;&bull;&bull;&bull;&bull;&bull;&bull;&bull;&bull;&bull;&bull;</code>
                                                    <button type="button" class="btn btn-default btn-xs" data-toggle="secret"
                                                            data-label-show="<la:message key="labels.access_token_show"/>"
                                                            data-label-hide="<la:message key="labels.access_token_hide"/>"
                                                            title="<la:message key="labels.access_token_show"/>"
                                                            aria-label="<la:message key="labels.access_token_show"/>">
                                                        <i class="fa fa-eye" aria-hidden="true"></i>
                                                    </button>
                                                    <button type="button" class="btn btn-default btn-xs" data-toggle="copy-secret"
                                                            data-label-copied="<la:message key="labels.access_token_copied"/>"
                                                            title="<la:message key="labels.access_token_copy"/>"
                                                            aria-label="<la:message key="labels.access_token_copy"/>">
                                                        <i class="fa fa-copy" aria-hidden="true"></i>
                                                    </button>
                                                    <span class="sr-only" role="status"></span>
                                                </span>
                                            </td>
                                        </tr>
                                    </c:if>
                                    <tr>
                                        <th><la:message key="labels.permissions"/></th>
                                        <td>${f:br(f:h(permissions))}<la:hidden
                                                property="permissions"/></td>
                                    </tr>
                                    <tr>
                                        <th><la:message
                                                key="labels.access_token_parameter_name"/></th>
                                        <td>${f:h(parameterName)}</td>
                                    </tr>
                                    <tr>
                                        <th><la:message
                                                key="labels.access_token_expires"/></th>
                                        <td>${f:h(expires)}<la:hidden property="expires"/></td>
                                    </tr>
                                    <tr>
                                        <th><la:message
                                                key="labels.access_token_updated_time"/></th>
                                        <td><fmt:formatDate value="${fe:date(updatedTime)}"
                                                            pattern="yyyy-MM-dd'T'HH:mm:ss"/></td>
                                    </tr>
                                    </tbody>
                                </table>
                            </div>
                            <div class="card-footer">
                                <jsp:include page="/WEB-INF/view/common/admin/crud/buttons.jsp"></jsp:include>
                            </div>
                        </div>
                    </div>
                </div>
            </la:form>

        </section>
    </main>
    <jsp:include page="/WEB-INF/view/common/admin/footer.jsp"></jsp:include>
</div>
<jsp:include page="/WEB-INF/view/common/admin/foot.jsp"></jsp:include>
</body>
${fe:html(false)}
