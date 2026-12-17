<%@page pageEncoding="UTF-8" contentType="text/html; charset=UTF-8" %>
<aside class="main-sidebar sidebar-dark-primary">
	<la:link href="/admin/" styleClass="brand-link text-center">
		<span class="brand-text">
		<c:if test="${empty requestScope.brandName or empty requestScope.logoPath}"><img src="${fe:url('/images/logo-head.png')}" alt="<la:message key="labels.header_brand_name" />" /></c:if
		><c:if test="${not empty requestScope.brandName and not empty requestScope.logoPath}"><img src="${f:h(fe:url(requestScope.logoPath))}" alt="${f:h(requestScope.brandName)}" /></c:if>
		</span>
	</la:link>
	<div class="sidebar">
		<c:if test="${fe:permission('admin-searchlist-view')}">
			<form action="<%=request.getContextPath()%>/admin/searchlist/search" method="GET" class="form-inline mt-2 sidebar-search">
				<div class="input-group">
					<input class="form-control form-control-sidebar" name="q" id="sidebarQuery"
						   maxlength="1000"
						   placeholder="<la:message key="labels.sidebar.placeholder_search" />"
						   aria-label="<la:message key="labels.sidebar.placeholder_search" />">
					<div class="input-group-append">
						<button class="btn btn-sidebar" type="submit" name="search" id="search-btn"
								aria-label="<la:message key="labels.crud_button_search" />">
							<i class="fa fa-search" aria-hidden="true"></i>
						</button>
					</div>
				</div>
			</form>
		</c:if>
		<nav class="mt-2" aria-label="<la:message key="labels.sidebar.menu" />">

		<ul class="nav nav-pills nav-sidebar flex-column" data-widget="treeview" role="menu">
			<li class="nav-header"><la:message key="labels.sidebar.menu" /></li>
			<c:if test="${fe:permission('admin-dashboard-view')}">
				<li class="nav-item">
					<a class="nav-link <c:if test="${requestScope.menuCategoryType=='dashboard'}">active</c:if>" <c:if test="${requestScope.menuCategoryType=='dashboard'}">aria-current="page"</c:if>
					   href="${fe:url('/admin/dashboard/')}">
						<i class="nav-icon fa fa-tachometer-alt" aria-hidden="true"></i>
						<p><la:message key="labels.menu_dashboard_config" /></p>
					</a>
				</li>
			</c:if>
				
            <c:if test="${fe:permission('admin-wizard-view') or fe:permission('admin-general-view') or fe:permission('admin-scheduler-view') or (fe:permission('admin-dict-view') and not fesenPluginless) or fe:permission('admin-accesstoken-view') or fe:permission('admin-plugin-view') or fe:permission('admin-storage-view') or fe:permission('admin-theme-view')}">
			<li class="nav-item has-treeview <c:if test="${requestScope.menuCategoryType=='system'}">menu-open</c:if>">
				<a href="#" role="button" class="nav-link <c:if test="${requestScope.menuCategoryType=='system'}">active</c:if>">
					<i class='nav-icon fa fa-laptop' aria-hidden="true"></i>
					<p>
						<la:message key="labels.menu_system" />
						<i class="right fas fa-angle-left"></i>
					</p>
				</a>
				<ul class="nav nav-treeview">
					<c:if test="${fe:permission('admin-wizard-view')}">
					<li class="nav-item">
						<a href="${fe:url('/admin/wizard/')}" class="nav-link <c:if test="${requestScope.menuType=='wizard'}">active</c:if>" <c:if test="${requestScope.menuType=='wizard'}">aria-current="page"</c:if>>
							<i class='fa fa-magic nav-icon' aria-hidden="true"></i>
							<p><la:message key="labels.menu_wizard" /></p>
						</a>
					</li>
					</c:if>
					<c:if test="${fe:permission('admin-general-view')}">
					<li class="nav-item">
						<a href="${fe:url('/admin/general/')}" class="nav-link <c:if test="${requestScope.menuType=='general'}">active</c:if>" <c:if test="${requestScope.menuType=='general'}">aria-current="page"</c:if>>
							<i class='fa fa-sliders-h nav-icon' aria-hidden="true"></i>
							<p><la:message key="labels.menu_crawl_config" /></p>
						</a>
					</li>
					</c:if>
					<c:if test="${fe:permission('admin-scheduler-view')}">
					<li class="nav-item">
						<a href="${fe:url('/admin/scheduler/')}" class="nav-link <c:if test="${requestScope.menuType=='scheduler'}">active</c:if>" <c:if test="${requestScope.menuType=='scheduler'}">aria-current="page"</c:if>>
							<i class='fa fa-clock nav-icon' aria-hidden="true"></i>
							<p><la:message key="labels.menu_scheduler_config" /></p>
						</a></li></c:if>
						
					<c:if test="${fe:permission('admin-dict-view') and not fesenPluginless}">
					<li class="nav-item">
						<a href="${fe:url('/admin/dict/')}" class="nav-link <c:if test="${requestScope.menuType=='dict'}">active</c:if>" <c:if test="${requestScope.menuType=='dict'}">aria-current="page"</c:if>>
							<i class='fa fa-book nav-icon' aria-hidden="true"></i>
							<p><la:message key="labels.menu_dict" /></p>
						</a>
					</li>
					</c:if>
					<c:if test="${fe:permission('admin-accesstoken-view')}">
					<li class="nav-item">
						<a href="${fe:url('/admin/accesstoken/')}"
						   class="nav-link <c:if test="${requestScope.menuType=='accessToken'}">active</c:if>" <c:if test="${requestScope.menuType=='accessToken'}">aria-current="page"</c:if>>
							<i class='fa fa-key nav-icon' aria-hidden="true"></i>
							<p><la:message key="labels.menu_access_token" /></p>
						</a>
					</li>
					</c:if>
					<c:if test="${fe:permission('admin-plugin-view')}">
					<li class="nav-item">
						<a href="${fe:url('/admin/plugin/')}" class="nav-link <c:if test="${requestScope.menuType=='plugin'}">active</c:if>" <c:if test="${requestScope.menuType=='plugin'}">aria-current="page"</c:if>>
							<i class='fa fa-plug nav-icon' aria-hidden="true"></i>
							<p><la:message key="labels.menu_plugin" /></p>
						</a>
					</li>
					</c:if>
					<c:if test="${fe:permission('admin-storage-view') and storageEnabled.booleanValue()}">
					<li class="nav-item">
						<a href="${fe:url('/admin/storage/')}" class="nav-link <c:if test="${requestScope.menuType=='storage'}">active</c:if>" <c:if test="${requestScope.menuType=='storage'}">aria-current="page"</c:if>>
							<i class='fa fa-hdd nav-icon' aria-hidden="true"></i>
							<p><la:message key="labels.menu_storage" /></p>
						</a>
					</li>
					</c:if>
					<c:if test="${fe:permission('admin-theme-view')}">
					<li class="nav-item">
						<a href="${fe:url('/admin/theme/')}" class="nav-link <c:if test="${requestScope.menuType=='theme'}">active</c:if>" <c:if test="${requestScope.menuType=='theme'}">aria-current="page"</c:if>>
							<i class='fa fa-palette nav-icon' aria-hidden="true"></i>
							<p><la:message key="labels.menu_theme" /></p>
						</a>
					</li>
					</c:if>
				</ul>
			</li>
			</c:if>
			<c:if test="${fe:permission('admin-webconfig-view') or fe:permission('admin-fileconfig-view') or fe:permission('admin-dataconfig-view') or fe:permission('admin-labeltype-view') or fe:permission('admin-tagtype-view') or fe:permission('admin-keymatch-view') or fe:permission('admin-boostdoc-view') or fe:permission('admin-relatedcontent-view') or fe:permission('admin-relatedquery-view') or fe:permission('admin-pathmap-view') or fe:permission('admin-webauth-view') or fe:permission('admin-fileauth-view') or fe:permission('admin-reqheader-view') or fe:permission('admin-duplicatehost-view')}">
			<li class="nav-item has-treeview <c:if test="${requestScope.menuCategoryType=='crawl'}">menu-open</c:if>">
				<a href="#" role="button" class="nav-link <c:if test="${requestScope.menuCategoryType=='crawl'}">active</c:if>">
					<i class='nav-icon fa fa-cogs' aria-hidden="true"></i>
					<p>
						<la:message key="labels.menu_crawl" />
						<i class="right fas fa-angle-left"></i>
					</p>
				</a>
				<ul class="nav nav-treeview">
					<c:if test="${fe:permission('admin-webconfig-view')}">
					<li class="nav-item">
						<a href="${fe:url('/admin/webconfig/')}" class="nav-link <c:if test="${requestScope.menuType=='webConfig'}">active</c:if>" <c:if test="${requestScope.menuType=='webConfig'}">aria-current="page"</c:if>>
							<i class='fa fa-globe nav-icon' aria-hidden="true"></i>
							<p><la:message key="labels.menu_web" /></p>
						</a></li></c:if>
						
					<c:if test="${fe:permission('admin-fileconfig-view')}">
					<li class="nav-item">
						<a href="${fe:url('/admin/fileconfig/')}"
						   class="nav-link <c:if test="${requestScope.menuType=='fileConfig'}">active</c:if>" <c:if test="${requestScope.menuType=='fileConfig'}">aria-current="page"</c:if>>
							<i class='fa fa-folder nav-icon' aria-hidden="true"></i>
							<p><la:message key="labels.menu_file_system" /></p>
						</a></li></c:if>
						
					<c:if test="${fe:permission('admin-dataconfig-view')}">
					<li class="nav-item">
						<a href="${fe:url('/admin/dataconfig/')}"
						   class="nav-link <c:if test="${requestScope.menuType=='dataConfig'}">active</c:if>" <c:if test="${requestScope.menuType=='dataConfig'}">aria-current="page"</c:if>>
							<i class='fa fa-database nav-icon' aria-hidden="true"></i>
							<p><la:message key="labels.menu_data_store" /></p>
						</a></li></c:if>
						
					<c:if test="${fe:permission('admin-labeltype-view')}">
					<li class="nav-item">
						<a href="${fe:url('/admin/labeltype/')}" class="nav-link <c:if test="${requestScope.menuType=='labelType'}">active</c:if>" <c:if test="${requestScope.menuType=='labelType'}">aria-current="page"</c:if>>
							<i class='fa fa-tag nav-icon' aria-hidden="true"></i>
							<p><la:message key="labels.menu_label_type" /></p>
						</a></li></c:if>
						
					<c:if test="${fe:permission('admin-tagtype-view')}">
					<li class="nav-item">
						<a href="${fe:url('/admin/tagtype/')}" class="nav-link <c:if test="${requestScope.menuType=='tagType'}">active</c:if>" <c:if test="${requestScope.menuType=='tagType'}">aria-current="page"</c:if>>
							<i class='fa fa-tags nav-icon' aria-hidden="true"></i>
							<p><la:message key="labels.menu_tag_type" /></p>
						</a></li></c:if>
						
					<c:if test="${fe:permission('admin-keymatch-view')}">
					<li class="nav-item">
						<a href="${fe:url('/admin/keymatch/')}" class="nav-link <c:if test="${requestScope.menuType=='keyMatch'}">active</c:if>" <c:if test="${requestScope.menuType=='keyMatch'}">aria-current="page"</c:if>>
							<i class='fa fa-crosshairs nav-icon' aria-hidden="true"></i>
							<p><la:message key="labels.menu_key_match" /></p>
						</a></li></c:if>
						
					<c:if test="${fe:permission('admin-boostdoc-view')}">
					<li class="nav-item">
						<a href="${fe:url('/admin/boostdoc/')}"
						   class="nav-link <c:if test="${requestScope.menuType=='boostDocumentRule'}">active</c:if>" <c:if test="${requestScope.menuType=='boostDocumentRule'}">aria-current="page"</c:if>>
							<i class='fa fa-arrow-up nav-icon' aria-hidden="true"></i>
							<p><la:message key="labels.menu_boost_document_rule" /></p>
						</a></li></c:if>
						
					<c:if test="${fe:permission('admin-relatedcontent-view')}">
					<li class="nav-item">
						<a href="${fe:url('/admin/relatedcontent/')}"
						   class="nav-link <c:if test="${requestScope.menuType=='relatedContent'}">active</c:if>" <c:if test="${requestScope.menuType=='relatedContent'}">aria-current="page"</c:if>>
							<i class='fa fa-link nav-icon' aria-hidden="true"></i>
							<p><la:message key="labels.menu_related_content" /></p>
						</a></li></c:if>
						
					<c:if test="${fe:permission('admin-relatedquery-view')}">
					<li class="nav-item">
						<a href="${fe:url('/admin/relatedquery/')}"
						   class="nav-link <c:if test="${requestScope.menuType=='relatedQuery'}">active</c:if>" <c:if test="${requestScope.menuType=='relatedQuery'}">aria-current="page"</c:if>>
							<i class='fa fa-exchange-alt nav-icon' aria-hidden="true"></i>
							<p><la:message key="labels.menu_related_query" /></p>
						</a></li></c:if>
						
					<c:if test="${fe:permission('admin-pathmap-view')}">
					<li class="nav-item">
						<a href="${fe:url('/admin/pathmap/')}" class="nav-link <c:if test="${requestScope.menuType=='pathMapping'}">active</c:if>" <c:if test="${requestScope.menuType=='pathMapping'}">aria-current="page"</c:if>>
							<i class='fa fa-sitemap nav-icon' aria-hidden="true"></i>
							<p><la:message key="labels.menu_path_mapping" /></p>
						</a></li></c:if>
						
					<c:if test="${fe:permission('admin-webauth-view')}">
					<li class="nav-item">
						<a href="${fe:url('/admin/webauth/')}"
						   class="nav-link <c:if test="${requestScope.menuType=='webAuthentication'}">active</c:if>" <c:if test="${requestScope.menuType=='webAuthentication'}">aria-current="page"</c:if>>
							<i class='fa fa-lock nav-icon' aria-hidden="true"></i>
							<p><la:message key="labels.menu_web_authentication" /></p>
						</a></li></c:if>
						
					<c:if test="${fe:permission('admin-fileauth-view')}">
					<li class="nav-item">
						<a href="${fe:url('/admin/fileauth/')}"
						   class="nav-link <c:if test="${requestScope.menuType=='fileAuthentication'}">active</c:if>" <c:if test="${requestScope.menuType=='fileAuthentication'}">aria-current="page"</c:if>>
							<i class='fa fa-shield-alt nav-icon' aria-hidden="true"></i>
							<p><la:message key="labels.menu_file_authentication" /></p>
						</a></li></c:if>
						
					<c:if test="${fe:permission('admin-reqheader-view')}">
					<li class="nav-item">
						<a href="${fe:url('/admin/reqheader/')}"
						   class="nav-link <c:if test="${requestScope.menuType=='requestHeader'}">active</c:if>" <c:if test="${requestScope.menuType=='requestHeader'}">aria-current="page"</c:if>>
							<i class='fa fa-heading nav-icon' aria-hidden="true"></i>
							<p><la:message key="labels.menu_request_header" /></p>
						</a></li></c:if>
						
					<c:if test="${fe:permission('admin-duplicatehost-view')}">
					<li class="nav-item">
						<a href="${fe:url('/admin/duplicatehost/')}"
						   class="nav-link <c:if test="${requestScope.menuType=='duplicateHost'}">active</c:if>" <c:if test="${requestScope.menuType=='duplicateHost'}">aria-current="page"</c:if>>
							<i class='fa fa-clone nav-icon' aria-hidden="true"></i>
							<p><la:message key="labels.menu_duplicate_host" /></p>
						</a></li></c:if>
						
				</ul></li></c:if>
						
			<c:if test="${fe:permission('admin-user-view') or fe:permission('admin-role-view') or fe:permission('admin-group-view')}">
			<li class="nav-item has-treeview <c:if test="${requestScope.menuCategoryType=='user'}">menu-open</c:if>">
				<a href="#" role="button" class="nav-link <c:if test="${requestScope.menuCategoryType=='user'}">active</c:if>">
					<i class='nav-icon fa fa-user' aria-hidden="true"></i>
					<p>
						<la:message key="labels.menu_user" />
						<i class="right fas fa-angle-left"></i>
					</p>
				</a>
				<ul class="nav nav-treeview">
					<c:if test="${fe:permission('admin-user-view')}">
					<li class="nav-item">
						<a href="${fe:url('/admin/user/')}" class="nav-link <c:if test="${requestScope.menuType=='user'}">active</c:if>" <c:if test="${requestScope.menuType=='user'}">aria-current="page"</c:if>>
							<i class='fa fa-user nav-icon' aria-hidden="true"></i>
							<p><la:message key="labels.menu_user" /></p>
						</a></li></c:if>

					<c:if test="${fe:permission('admin-role-view')}">
					<li class="nav-item">
						<a href="${fe:url('/admin/role/')}" class="nav-link <c:if test="${requestScope.menuType=='role'}">active</c:if>" <c:if test="${requestScope.menuType=='role'}">aria-current="page"</c:if>>
							<i class='fa fa-user-tag nav-icon' aria-hidden="true"></i>
							<p><la:message key="labels.menu_role" /></p>
						</a></li></c:if>

					<c:if test="${fe:permission('admin-group-view')}">
					<li class="nav-item">
						<a href="${fe:url('/admin/group/')}" class="nav-link <c:if test="${requestScope.menuType=='group'}">active</c:if>" <c:if test="${requestScope.menuType=='group'}">aria-current="page"</c:if>>
							<i class='fa fa-users nav-icon' aria-hidden="true"></i>
							<p><la:message key="labels.menu_group" /></p>
						</a></li></c:if>

				</ul></li></c:if>

			<c:if test="${fe:permission('admin-suggest-view') or fe:permission('admin-elevateword-view') or fe:permission('admin-badword-view')}">

			<li class="nav-item has-treeview <c:if test="${requestScope.menuCategoryType=='suggest'}">menu-open</c:if>">
				<a href="#" role="button" class="nav-link <c:if test="${requestScope.menuCategoryType=='suggest'}">active</c:if>">
					<i class='nav-icon fa fa-list' aria-hidden="true"></i>
					<p>
						<la:message key="labels.menu_suggest" />
						<i class="right fas fa-angle-left"></i>
					</p>
				</a>
				<ul class="nav nav-treeview">
					<c:if test="${fe:permission('admin-suggest-view')}">
					<li class="nav-item">
						<a href="${fe:url('/admin/suggest/')}" class="nav-link <c:if test="${requestScope.menuType=='suggestWord'}">active</c:if>" <c:if test="${requestScope.menuType=='suggestWord'}">aria-current="page"</c:if>>
							<i class='fa fa-lightbulb nav-icon' aria-hidden="true"></i>
							<p><la:message key="labels.menu_suggest_word" /></p>
						</a></li></c:if>

					<c:if test="${fe:permission('admin-elevateword-view')}">
					<li class="nav-item">
						<a href="${fe:url('/admin/elevateword/')}"
						   class="nav-link <c:if test="${requestScope.menuType=='elevateWord'}">active</c:if>" <c:if test="${requestScope.menuType=='elevateWord'}">aria-current="page"</c:if>>
							<i class='fa fa-level-up-alt nav-icon' aria-hidden="true"></i>
							<p><la:message key="labels.menu_elevate_word" /></p>
						</a></li></c:if>

					<c:if test="${fe:permission('admin-badword-view')}">
					<li class="nav-item">
						<a href="${fe:url('/admin/badword/')}" class="nav-link <c:if test="${requestScope.menuType=='badWord'}">active</c:if>" <c:if test="${requestScope.menuType=='badWord'}">aria-current="page"</c:if>>
							<i class='fa fa-ban nav-icon' aria-hidden="true"></i>
							<p><la:message key="labels.menu_bad_word" /></p>
						</a></li></c:if>

				</ul></li></c:if>

			<c:if test="${fe:permission('admin-systeminfo-view') or fe:permission('admin-searchlog-view') or fe:permission('admin-joblog-view') or fe:permission('admin-crawlinginfo-view') or fe:permission('admin-log-view') or fe:permission('admin-failureurl-view') or fe:permission('admin-searchlist-view') or fe:permission('admin-docreport-view') or fe:permission('admin-backup-view') or fe:permission('admin-maintenance-view')}">
			<li class="nav-item has-treeview <c:if test="${requestScope.menuCategoryType=='log'}">menu-open</c:if>">
				<a href="#" role="button" class="nav-link <c:if test="${requestScope.menuCategoryType=='log'}">active</c:if>">
					<i class='nav-icon fa fa-rss' aria-hidden="true"></i>
					<p>
						<la:message key="labels.menu_system_log" />
						<i class="right fas fa-angle-left"></i>
					</p>
				</a>
				<ul class="nav nav-treeview">
					<c:if test="${fe:permission('admin-systeminfo-view')}">
					<li class="nav-item">
						<a href="${fe:url('/admin/systeminfo/')}"
						   class="nav-link <c:if test="${requestScope.menuType=='systemInfo'}">active</c:if>" <c:if test="${requestScope.menuType=='systemInfo'}">aria-current="page"</c:if>>
							<i class='fa fa-info-circle nav-icon' aria-hidden="true"></i>
							<p><la:message key="labels.menu_system_info" /></p>
						</a></li></c:if>

					<c:if test="${fe:permission('admin-searchlog-view')}">
					<li class="nav-item">
						<a href="${fe:url('/admin/searchlog/')}" class="nav-link <c:if test="${requestScope.menuType=='searchLog'}">active</c:if>" <c:if test="${requestScope.menuType=='searchLog'}">aria-current="page"</c:if>>
							<i class='fa fa-search nav-icon' aria-hidden="true"></i>
							<p><la:message key="labels.menu_searchLog" /></p>
						</a></li></c:if>

					<c:if test="${fe:permission('admin-joblog-view')}">
					<li class="nav-item">
						<a href="${fe:url('/admin/joblog/')}" class="nav-link <c:if test="${requestScope.menuType=='jobLog'}">active</c:if>" <c:if test="${requestScope.menuType=='jobLog'}">aria-current="page"</c:if>>
							<i class='fa fa-history nav-icon' aria-hidden="true"></i>
							<p><la:message key="labels.menu_jobLog" /></p>
						</a></li></c:if>

					<c:if test="${fe:permission('admin-crawlinginfo-view')}">
					<li class="nav-item">
						<a href="${fe:url('/admin/crawlinginfo/')}"
						   class="nav-link <c:if test="${requestScope.menuType=='crawlingInfo'}">active</c:if>" <c:if test="${requestScope.menuType=='crawlingInfo'}">aria-current="page"</c:if>>
							<i class='fa fa-spider nav-icon' aria-hidden="true"></i>
							<p><la:message key="labels.menu_crawling_info" /></p>
						</a></li></c:if>

					<c:if test="${fe:permission('admin-log-view')}">
					<li class="nav-item">
						<a href="${fe:url('/admin/log/')}" class="nav-link <c:if test="${requestScope.menuType=='log'}">active</c:if>" <c:if test="${requestScope.menuType=='log'}">aria-current="page"</c:if>>
							<i class='fa fa-file-alt nav-icon' aria-hidden="true"></i>
							<p><la:message key="labels.menu_log" /></p>
						</a></li></c:if>

					<c:if test="${fe:permission('admin-failureurl-view')}">
					<li class="nav-item">
						<a href="${fe:url('/admin/failureurl/')}"
						   class="nav-link <c:if test="${requestScope.menuType=='failureUrl'}">active</c:if>" <c:if test="${requestScope.menuType=='failureUrl'}">aria-current="page"</c:if>>
							<i class='fa fa-exclamation-triangle nav-icon' aria-hidden="true"></i>
							<p><la:message key="labels.menu_failure_url" /></p>
						</a></li></c:if>

					<c:if test="${fe:permission('admin-searchlist-view')}">
					<li class="nav-item">
						<a href="${fe:url('/admin/searchlist/')}"
						   class="nav-link <c:if test="${requestScope.menuType=='searchList'}">active</c:if>" <c:if test="${requestScope.menuType=='searchList'}">aria-current="page"</c:if>>
							<i class='fa fa-th-list nav-icon' aria-hidden="true"></i>
							<p><la:message key="labels.menu_search_list" /></p>
						</a></li></c:if>

					<c:if test="${fe:permission('admin-docreport-view')}">
					<li class="nav-item">
						<a href="${fe:url('/admin/docreport/')}"
						   class="nav-link <c:if test="${requestScope.menuType=='docReport'}">active</c:if>" <c:if test="${requestScope.menuType=='docReport'}">aria-current="page"</c:if>>
							<i class='fa fa-clone nav-icon' aria-hidden="true"></i>
							<p><la:message key="labels.menu_doc_report" /></p>
						</a></li></c:if>

					<c:if test="${fe:permission('admin-backup-view')}">
					<li class="nav-item">
						<a href="${fe:url('/admin/backup/')}" class="nav-link <c:if test="${requestScope.menuType=='backup'}">active</c:if>" <c:if test="${requestScope.menuType=='backup'}">aria-current="page"</c:if>>
							<i class='fa fa-download nav-icon' aria-hidden="true"></i>
							<p><la:message key="labels.menu_backup" /></p>
						</a></li></c:if>

					<c:if test="${fe:permission('admin-maintenance-view')}">
					<li class="nav-item">
						<a href="${fe:url('/admin/maintenance/')}"
						   class="nav-link <c:if test="${requestScope.menuType=='maintenance'}">active</c:if>" <c:if test="${requestScope.menuType=='maintenance'}">aria-current="page"</c:if>>
							<i class='fa fa-wrench nav-icon' aria-hidden="true"></i>
							<p><la:message key="labels.menu_maintenance" /></p>
						</a></li></c:if>

				</ul></li></c:if>

			<c:if test="${fe:fileExists('/WEB-INF/view/common/admin/sidebar_extra.jsp')}">
				<c:import url="/WEB-INF/view/common/admin/sidebar_extra.jsp" />
			</c:if>
		</ul>
		</nav>
	</div>
</aside>
