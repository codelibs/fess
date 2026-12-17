<%@page pageEncoding="UTF-8" contentType="text/html; charset=UTF-8"%>
<ol class="breadcrumb float-sm-right">
	<c:if test="${requestScope.menuCategoryType == 'system'}">
		<li class="breadcrumb-item"><la:message key="labels.menu_system" /></li>
	</c:if>
	<c:if test="${requestScope.menuCategoryType == 'crawl'}">
		<li class="breadcrumb-item"><la:message key="labels.menu_crawl" /></li>
	</c:if>
	<c:if test="${requestScope.menuCategoryType == 'user'}">
		<li class="breadcrumb-item"><la:message key="labels.menu_user" /></li>
	</c:if>
	<c:if test="${requestScope.menuCategoryType == 'suggest'}">
		<li class="breadcrumb-item"><la:message key="labels.menu_suggest" /></li>
	</c:if>
	<c:if test="${requestScope.menuCategoryType == 'log'}">
		<li class="breadcrumb-item"><la:message key="labels.menu_system_log" /></li>
	</c:if>
	<c:if test="${crudMode == null}">
		<li class="breadcrumb-item active"><la:message key="labels.crud_link_list" /></li>
	</c:if>
	<c:if test="${crudMode != null}">
		<li class="breadcrumb-item"><la:link href="../list">
				<la:message key="labels.crud_link_list" />
			</la:link></li>
	</c:if>
	<c:if test="${crudMode == 1}">
		<li class="breadcrumb-item active"><la:message key="labels.crud_link_create" /></li>
	</c:if>
	<c:if test="${crudMode == 2}">
		<li class="breadcrumb-item active"><la:message key="labels.crud_link_edit" /></li>
	</c:if>
	<c:if test="${crudMode == 3}">
		<li class="breadcrumb-item active"><la:message key="labels.crud_link_delete" /></li>
	</c:if>
	<c:if test="${crudMode == 4}">
		<li class="breadcrumb-item active"><la:message key="labels.crud_link_details" /></li>
	</c:if>
</ol>