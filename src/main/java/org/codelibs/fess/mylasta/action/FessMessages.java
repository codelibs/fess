/*
 * Copyright 2012-2025 CodeLibs Project and the Others.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND,
 * either express or implied. See the License for the specific language
 * governing permissions and limitations under the License.
 */
package org.codelibs.fess.mylasta.action;

import org.lastaflute.core.message.UserMessage;

/**
 * The keys for message.
 * @author FreeGen
 */
public class FessMessages extends FessLabels {

    /** The serial version UID for object serialization. (Default) */
    private static final long serialVersionUID = 1L;

    /** The key of the message: &lt;ul class="has-error" role="alert"&gt; */
    public static final String ERRORS_HEADER = "{errors.header}";

    /** The key of the message: &lt;/ul&gt; */
    public static final String ERRORS_FOOTER = "{errors.footer}";

    /** The key of the message: &lt;li&gt;&lt;i class="fa fa-exclamation-circle"&gt;&lt;/i&gt; */
    public static final String ERRORS_PREFIX = "{errors.prefix}";

    /** The key of the message: &lt;/li&gt; */
    public static final String ERRORS_SUFFIX = "{errors.suffix}";

    /** The key of the message: {item} must be false. */
    public static final String CONSTRAINTS_AssertFalse_MESSAGE = "{constraints.AssertFalse.message}";

    /** The key of the message: {item} must be true. */
    public static final String CONSTRAINTS_AssertTrue_MESSAGE = "{constraints.AssertTrue.message}";

    /** The key of the message: {item} must be less than {value}. */
    public static final String CONSTRAINTS_DecimalMax_MESSAGE = "{constraints.DecimalMax.message}";

    /** The key of the message: {item} must be greater than {value}. */
    public static final String CONSTRAINTS_DecimalMin_MESSAGE = "{constraints.DecimalMin.message}";

    /** The key of the message: {item} must be a number. (expected: &lt;number&gt;.&lt;number&gt;) */
    public static final String CONSTRAINTS_Digits_MESSAGE = "{constraints.Digits.message}";

    /** The key of the message: {item} must be a future value. */
    public static final String CONSTRAINTS_Future_MESSAGE = "{constraints.Future.message}";

    /** The key of the message: {item} must be less than or equal to {value}. */
    public static final String CONSTRAINTS_Max_MESSAGE = "{constraints.Max.message}";

    /** The key of the message: {item} must be greater than or equal to {value}. */
    public static final String CONSTRAINTS_Min_MESSAGE = "{constraints.Min.message}";

    /** The key of the message: {item} is required. */
    public static final String CONSTRAINTS_NotNull_MESSAGE = "{constraints.NotNull.message}";

    /** The key of the message: {item} must be null. */
    public static final String CONSTRAINTS_Null_MESSAGE = "{constraints.Null.message}";

    /** The key of the message: {item} must be a past value. */
    public static final String CONSTRAINTS_Past_MESSAGE = "{constraints.Past.message}";

    /** The key of the message: {item} does not match "{regexp}". */
    public static final String CONSTRAINTS_Pattern_MESSAGE = "{constraints.Pattern.message}";

    /** The key of the message: The size of {item} must be between {min} and {max}. */
    public static final String CONSTRAINTS_Size_MESSAGE = "{constraints.Size.message}";

    /** The key of the message: {item} is an invalid credit card number. */
    public static final String CONSTRAINTS_CreditCardNumber_MESSAGE = "{constraints.CreditCardNumber.message}";

    /** The key of the message: {item} is an invalid {type} barcode. */
    public static final String CONSTRAINTS_EAN_MESSAGE = "{constraints.EAN.message}";

    /** The key of the message: {item} is not a valid email address. */
    public static final String CONSTRAINTS_Email_MESSAGE = "{constraints.Email.message}";

    /** The key of the message: The length of {item} must be between {min} and {max}. */
    public static final String CONSTRAINTS_Length_MESSAGE = "{constraints.Length.message}";

    /** The key of the message: The Luhn Modulo 11 checksum of {value} is incorrect. */
    public static final String CONSTRAINTS_LuhnCheck_MESSAGE = "{constraints.LuhnCheck.message}";

    /** The key of the message: The Modulo 10 checksum of {value} is incorrect. */
    public static final String CONSTRAINTS_Mod10Check_MESSAGE = "{constraints.Mod10Check.message}";

    /** The key of the message: The Modulo 11 checksum of {value} is incorrect. */
    public static final String CONSTRAINTS_Mod11Check_MESSAGE = "{constraints.Mod11Check.message}";

    /** The key of the message: The {modType} checksum of {value} is incorrect. */
    public static final String CONSTRAINTS_ModCheck_MESSAGE = "{constraints.ModCheck.message}";

    /** The key of the message: {item} is required. */
    public static final String CONSTRAINTS_NotBlank_MESSAGE = "{constraints.NotBlank.message}";

    /** The key of the message: {item} is required. */
    public static final String CONSTRAINTS_NotEmpty_MESSAGE = "{constraints.NotEmpty.message}";

    /** The key of the message: The script expression "{script}" is not true. */
    public static final String CONSTRAINTS_ParametersScriptAssert_MESSAGE = "{constraints.ParametersScriptAssert.message}";

    /** The key of the message: {item} must be between {min} and {max}. */
    public static final String CONSTRAINTS_Range_MESSAGE = "{constraints.Range.message}";

    /** The key of the message: {item} contains unsafe HTML content. */
    public static final String CONSTRAINTS_SafeHtml_MESSAGE = "{constraints.SafeHtml.message}";

    /** The key of the message: The script expression "{script}" is not true. */
    public static final String CONSTRAINTS_ScriptAssert_MESSAGE = "{constraints.ScriptAssert.message}";

    /** The key of the message: {item} is not a valid URL. */
    public static final String CONSTRAINTS_URL_MESSAGE = "{constraints.URL.message}";

    /** The key of the message: {item} is required. */
    public static final String CONSTRAINTS_Required_MESSAGE = "{constraints.Required.message}";

    /** The key of the message: {item} must be a number. */
    public static final String CONSTRAINTS_TypeInteger_MESSAGE = "{constraints.TypeInteger.message}";

    /** The key of the message: {item} must be a number. */
    public static final String CONSTRAINTS_TypeLong_MESSAGE = "{constraints.TypeLong.message}";

    /** The key of the message: {item} must be a number. */
    public static final String CONSTRAINTS_TypeFloat_MESSAGE = "{constraints.TypeFloat.message}";

    /** The key of the message: {item} must be a number. */
    public static final String CONSTRAINTS_TypeDouble_MESSAGE = "{constraints.TypeDouble.message}";

    /** The key of the message: {item} cannot be converted to {propertyType}. */
    public static final String CONSTRAINTS_TypeAny_MESSAGE = "{constraints.TypeAny.message}";

    /** The key of the message: {item} has an unrecognized URI. */
    public static final String CONSTRAINTS_UriType_MESSAGE = "{constraints.UriType.message}";

    /** The key of the message: {item} is not a valid CRON expression. */
    public static final String CONSTRAINTS_CronExpression_MESSAGE = "{constraints.CronExpression.message}";

    /** The key of the message: {item} has an invalid regular expression. */
    public static final String CONSTRAINTS_RegexPattern_MESSAGE = "{constraints.RegexPattern.message}";

    /** The key of the message: Login failed. */
    public static final String ERRORS_LOGIN_FAILURE = "{errors.login.failure}";

    /** The key of the message: Illegal transition. Please try again. */
    public static final String ERRORS_APP_ILLEGAL_TRANSITION = "{errors.app.illegal.transition}";

    /** The key of the message: It may have been deleted by another process. Please try again. */
    public static final String ERRORS_APP_DB_ALREADY_DELETED = "{errors.app.db.already.deleted}";

    /** The key of the message: It may have been updated by another process. Please try again. */
    public static final String ERRORS_APP_DB_ALREADY_UPDATED = "{errors.app.db.already.updated}";

    /** The key of the message: The data already exists. Please try again. */
    public static final String ERRORS_APP_DB_ALREADY_EXISTS = "{errors.app.db.already.exists}";

    /** The key of the message: It may have been processed before this request. Please try again. */
    public static final String ERRORS_APP_DOUBLE_SUBMIT_REQUEST = "{errors.app.double.submit.request}";

    /** The key of the message: Invalid username or password. */
    public static final String ERRORS_login_error = "{errors.login_error}";

    /** The key of the message: SSO login process failed. */
    public static final String ERRORS_sso_login_error = "{errors.sso_login_error}";

    /** The key of the message: SSO logout process failed. You may still be signed in to the identity provider. */
    public static final String ERRORS_sso_logout_error = "{errors.sso_logout_error}";

    /** The key of the message: The search engine is not available. Please try again later. */
    public static final String ERRORS_search_engine_unavailable = "{errors.search_engine_unavailable}";

    /** The key of the message: Could not find {0}. */
    public static final String ERRORS_could_not_find_log_file = "{errors.could_not_find_log_file}";

    /** The key of the message: Failed to start a crawl process. */
    public static final String ERRORS_failed_to_start_crawl_process = "{errors.failed_to_start_crawl_process}";

    /** The key of the message: Failed to create a crawling config at a wizard. */
    public static final String ERRORS_failed_to_create_crawling_config_at_wizard = "{errors.failed_to_create_crawling_config_at_wizard}";

    /** The key of the message: Not found. Cause: {0} */
    public static final String ERRORS_not_found_on_file_system = "{errors.not_found_on_file_system}";

    /** The key of the message: Could not open {0}.&lt;br&gt;Please check if the file is associated with an application. */
    public static final String ERRORS_could_not_open_on_system = "{errors.could_not_open_on_system}";

    /** The key of the message: No more results can be displayed. */
    public static final String ERRORS_result_size_exceeded = "{errors.result_size_exceeded}";

    /** The key of the message: The start position must be 0 or greater. */
    public static final String ERRORS_invalid_start_position = "{errors.invalid_start_position}";

    /** The key of the message: The offset must be 0 or greater. */
    public static final String ERRORS_invalid_offset = "{errors.invalid_offset}";

    /** The key of the message: num must be positive, got: {0} */
    public static final String ERRORS_invalid_page_size = "{errors.invalid_page_size}";

    /** The key of the message: facet.size and facet.minDocCount must be integers */
    public static final String ERRORS_invalid_facet_number = "{errors.invalid_facet_number}";

    /** The key of the message: facet.size must be positive, got: {0} */
    public static final String ERRORS_invalid_facet_size = "{errors.invalid_facet_size}";

    /** The key of the message: {0} exceeds the maximum length of {1} */
    public static final String ERRORS_param_too_long = "{errors.param_too_long}";

    /** The key of the message: {0} exceeds the maximum number of values: {1} */
    public static final String ERRORS_param_too_many_values = "{errors.param_too_many_values}";

    /** The key of the message: {0} exceeds the maximum number of distinct names: {1} */
    public static final String ERRORS_param_too_many_names = "{errors.param_too_many_names}";

    /** The key of the message: Failed to delete the file {0}. */
    public static final String ERRORS_failed_to_delete_file = "{errors.failed_to_delete_file}";

    /** The key of the message: Doc ID is not found. Cause: {0} */
    public static final String ERRORS_docid_not_found = "{errors.docid_not_found}";

    /** The key of the message: The URL for the document ID is not found. Cause: {0} */
    public static final String ERRORS_document_not_found = "{errors.document_not_found}";

    /** The key of the message: Could not load from this server. Cause: {0} */
    public static final String ERRORS_not_load_from_server = "{errors.not_load_from_server}";

    /** The key of the message: Failed to start a job: {0}. */
    public static final String ERRORS_failed_to_start_job = "{errors.failed_to_start_job}";

    /** The key of the message: Failed to stop a job: {0}. */
    public static final String ERRORS_failed_to_stop_job = "{errors.failed_to_stop_job}";

    /** The key of the message: Failed to download a synonym file. */
    public static final String ERRORS_failed_to_download_synonym_file = "{errors.failed_to_download_synonym_file}";

    /** The key of the message: Failed to upload a synonym file. */
    public static final String ERRORS_failed_to_upload_synonym_file = "{errors.failed_to_upload_synonym_file}";

    /** The key of the message: Failed to download a stemmer override file. */
    public static final String ERRORS_failed_to_download_stemmeroverride_file = "{errors.failed_to_download_stemmeroverride_file}";

    /** The key of the message: Failed to upload a stemmer override file. */
    public static final String ERRORS_failed_to_upload_stemmeroverride_file = "{errors.failed_to_upload_stemmeroverride_file}";

    /** The key of the message: Failed to download a Kuromoji file. */
    public static final String ERRORS_failed_to_download_kuromoji_file = "{errors.failed_to_download_kuromoji_file}";

    /** The key of the message: Failed to upload a Kuromoji file. */
    public static final String ERRORS_failed_to_upload_kuromoji_file = "{errors.failed_to_upload_kuromoji_file}";

    /** The key of the message: Failed to download a protwords file. */
    public static final String ERRORS_failed_to_download_protwords_file = "{errors.failed_to_download_protwords_file}";

    /** The key of the message: Failed to upload a protwords file. */
    public static final String ERRORS_failed_to_upload_protwords_file = "{errors.failed_to_upload_protwords_file}";

    /** The key of the message: Failed to download a stopwords file. */
    public static final String ERRORS_failed_to_download_stopwords_file = "{errors.failed_to_download_stopwords_file}";

    /** The key of the message: Failed to upload a stopwords file. */
    public static final String ERRORS_failed_to_upload_stopwords_file = "{errors.failed_to_upload_stopwords_file}";

    /** The key of the message: Failed to download an elevate word file. */
    public static final String ERRORS_failed_to_download_elevate_file = "{errors.failed_to_download_elevate_file}";

    /** The key of the message: Failed to upload an elevate word file. */
    public static final String ERRORS_failed_to_upload_elevate_file = "{errors.failed_to_upload_elevate_file}";

    /** The key of the message: Failed to download a bad word file. */
    public static final String ERRORS_failed_to_download_badword_file = "{errors.failed_to_download_badword_file}";

    /** The key of the message: Failed to upload a bad word file. */
    public static final String ERRORS_failed_to_upload_badword_file = "{errors.failed_to_upload_badword_file}";

    /** The key of the message: Failed to download a mapping file. */
    public static final String ERRORS_failed_to_download_mapping_file = "{errors.failed_to_download_mapping_file}";

    /** The key of the message: Failed to upload a mapping file. */
    public static final String ERRORS_failed_to_upload_mapping_file = "{errors.failed_to_upload_mapping_file}";

    /** The key of the message: {0} is invalid as a token. */
    public static final String ERRORS_invalid_kuromoji_token = "{errors.invalid_kuromoji_token}";

    /** The key of the message: The number of segmentation for {0} and {1} is different. */
    public static final String ERRORS_invalid_kuromoji_segmentation = "{errors.invalid_kuromoji_segmentation}";

    /** The key of the message: The segmentation {0} does not match the token {1}. */
    public static final String ERRORS_invalid_kuromoji_segmentation_token = "{errors.invalid_kuromoji_segmentation_token}";

    /** The key of the message: Line {0} of the file cannot be loaded by the search engine. Check its format, and whether it repeats an earlier line. */
    public static final String ERRORS_invalid_dictionary_line = "{errors.invalid_dictionary_line}";

    /** The key of the message: {0} is already registered as a token. */
    public static final String ERRORS_duplicate_kuromoji_token = "{errors.duplicate_kuromoji_token}";

    /** The key of the message: {0} is already registered as an input. */
    public static final String ERRORS_duplicate_char_mapping_input = "{errors.duplicate_char_mapping_input}";

    /** The key of the message: {1} is invalid for {0}. */
    public static final String ERRORS_invalid_str_is_included = "{errors.invalid_str_is_included}";

    /** The key of the message: {0} is not a registered role or group id. Use the id from the role or group list, not the name. */
    public static final String ERRORS_invalid_role_or_group_id = "{errors.invalid_role_or_group_id}";

    /** The key of the message: Password is required. */
    public static final String ERRORS_blank_password = "{errors.blank_password}";

    /** The key of the message: Password must be at least {0} characters long. */
    public static final String ERRORS_password_length = "{errors.password_length}";

    /** The key of the message: Password must be no longer than {0} bytes. */
    public static final String ERRORS_password_too_long = "{errors.password_too_long}";

    /** The key of the message: Password must contain at least one uppercase letter. */
    public static final String ERRORS_password_no_uppercase = "{errors.password_no_uppercase}";

    /** The key of the message: Password must contain at least one lowercase letter. */
    public static final String ERRORS_password_no_lowercase = "{errors.password_no_lowercase}";

    /** The key of the message: Password must contain at least one digit. */
    public static final String ERRORS_password_no_digit = "{errors.password_no_digit}";

    /** The key of the message: Password must contain at least one special character. */
    public static final String ERRORS_password_no_special_char = "{errors.password_no_special_char}";

    /** The key of the message: Password is not allowed. Please choose a different password. */
    public static final String ERRORS_password_is_blacklisted = "{errors.password_is_blacklisted}";

    /** The key of the message: Does not match a confirmation password. */
    public static final String ERRORS_invalid_confirm_password = "{errors.invalid_confirm_password}";

    /** The key of the message: A crawler is running. You cannot delete documents. */
    public static final String ERRORS_cannot_delete_doc_because_of_running = "{errors.cannot_delete_doc_because_of_running}";

    /** The key of the message: Failed to delete a document. */
    public static final String ERRORS_failed_to_delete_doc_in_admin = "{errors.failed_to_delete_doc_in_admin}";

    /** The key of the message: Failed to send a test mail. */
    public static final String ERRORS_failed_to_send_testmail = "{errors.failed_to_send_testmail}";

    /** The key of the message: The specified query has an unknown condition. */
    public static final String ERRORS_invalid_query_unknown = "{errors.invalid_query_unknown}";

    /** The key of the message: The given query is invalid. */
    public static final String ERRORS_invalid_query_parse_error = "{errors.invalid_query_parse_error}";

    /** The key of the message: The specified sort {0} is invalid. */
    public static final String ERRORS_invalid_query_sort_value = "{errors.invalid_query_sort_value}";

    /** The key of the message: The specified sort {0} is unsupported. */
    public static final String ERRORS_invalid_query_unsupported_sort_field = "{errors.invalid_query_unsupported_sort_field}";

    /** The key of the message: The specified sort order {0} is unsupported. */
    public static final String ERRORS_invalid_query_unsupported_sort_order = "{errors.invalid_query_unsupported_sort_order}";

    /** The key of the message: The specified facet {0} is unsupported. */
    public static final String ERRORS_invalid_query_unsupported_facet_field = "{errors.invalid_query_unsupported_facet_field}";

    /** The key of the message: The specified track_total_hits {0} is unsupported. */
    public static final String ERRORS_invalid_query_unsupported_track_total_hits = "{errors.invalid_query_unsupported_track_total_hits}";

    /** The key of the message: Could not process the specified query. */
    public static final String ERRORS_invalid_query_cannot_process = "{errors.invalid_query_cannot_process}";

    /** The key of the message: Only the first {0} results can be retrieved (start position + page size). Go to an earlier page or narrow down the search. */
    public static final String ERRORS_invalid_query_result_window_exceeded = "{errors.invalid_query_result_window_exceeded}";

    /** The key of the message: The page is beyond the results that can be retrieved. Go to an earlier page or narrow down the search. */
    public static final String ERRORS_invalid_query_result_window_unknown = "{errors.invalid_query_result_window_unknown}";

    /** The key of the message: The mode is incorrect. (not {0}, but {1}) */
    public static final String ERRORS_crud_invalid_mode = "{errors.crud_invalid_mode}";

    /** The key of the message: Failed to create a new data. */
    public static final String ERRORS_crud_failed_to_create_instance = "{errors.crud_failed_to_create_instance}";

    /** The key of the message: Failed to create a new data. ({0}) */
    public static final String ERRORS_crud_failed_to_create_crud_table = "{errors.crud_failed_to_create_crud_table}";

    /** The key of the message: Failed to update the data. ({0}) */
    public static final String ERRORS_crud_failed_to_update_crud_table = "{errors.crud_failed_to_update_crud_table}";

    /** The key of the message: Failed to delete the data. ({0}) */
    public static final String ERRORS_crud_failed_to_delete_crud_table = "{errors.crud_failed_to_delete_crud_table}";

    /** The key of the message: The data {0} is not found. */
    public static final String ERRORS_crud_could_not_find_crud_table = "{errors.crud_could_not_find_crud_table}";

    /** The key of the message: A file system URL cannot be set or changed on this screen. */
    public static final String ERRORS_file_url_not_editable = "{errors.file_url_not_editable}";

    /** The key of the message: Could not find any backup index. */
    public static final String ERRORS_could_not_find_backup_index = "{errors.could_not_find_backup_index}";

    /** The key of the message: The current password is not correct. */
    public static final String ERRORS_no_user_for_changing_password = "{errors.no_user_for_changing_password}";

    /** The key of the message: Failed to change your password. */
    public static final String ERRORS_failed_to_change_password = "{errors.failed_to_change_password}";

    /** The key of the message: Unknown version for upgrade. */
    public static final String ERRORS_unknown_version_for_upgrade = "{errors.unknown_version_for_upgrade}";

    /** The key of the message: Failed to upgrade from {0}. */
    public static final String ERRORS_failed_to_upgrade_from = "{errors.failed_to_upgrade_from}";

    /** The key of the message: Failed to start re-indexing from {0} to {1}. */
    public static final String ERRORS_failed_to_reindex = "{errors.failed_to_reindex}";

    /** The key of the message: Failed to rebuild config indices. */
    public static final String ERRORS_failed_to_rebuild_config_index = "{errors.failed_to_rebuild_config_index}";

    /** The key of the message: Please select at least one target index to rebuild. */
    public static final String ERRORS_no_target_index_selected = "{errors.no_target_index_selected}";

    /** The key of the message: The operation is already running on {0}. */
    public static final String ERRORS_operation_already_running = "{errors.operation_already_running}";

    /** The key of the message: Changes are not accepted while the configuration indices are being rebuilt. Try again after the rebuild finishes. */
    public static final String ERRORS_read_only_during_rebuild = "{errors.read_only_during_rebuild}";

    /** The key of the message: The operation was not started because jobs are running: {0}. Wait for them to finish, or stop them, and try again. */
    public static final String ERRORS_operation_while_jobs_running = "{errors.operation_while_jobs_running}";

    /** The key of the message: Failed to read a request file: {0} */
    public static final String ERRORS_failed_to_read_request_file = "{errors.failed_to_read_request_file}";

    /** The key of the message: Invalid header line: {0} */
    public static final String ERRORS_invalid_header_for_request_file = "{errors.invalid_header_for_request_file}";

    /** The key of the message: You cannot delete a user who is logged in. */
    public static final String ERRORS_could_not_delete_logged_in_user = "{errors.could_not_delete_logged_in_user}";

    /** The key of the message: Unauthorized request. */
    public static final String ERRORS_unauthorized_request = "{errors.unauthorized_request}";

    /** The key of the message: Failed to print a thread dump. */
    public static final String ERRORS_failed_to_print_thread_dump = "{errors.failed_to_print_thread_dump}";

    /** The key of the message: {0} is not supported. */
    public static final String ERRORS_file_is_not_supported = "{errors.file_is_not_supported}";

    /** The key of the message: {0} is not found. */
    public static final String ERRORS_plugin_file_is_not_found = "{errors.plugin_file_is_not_found}";

    /** The key of the message: Failed to install {0}. */
    public static final String ERRORS_failed_to_install_plugin = "{errors.failed_to_install_plugin}";

    /** The key of the message: Could not find available plugins. */
    public static final String ERRORS_failed_to_find_plugins = "{errors.failed_to_find_plugins}";

    /** The key of the message: Failed to process a request: {0} */
    public static final String ERRORS_failed_to_process_sso_request = "{errors.failed_to_process_sso_request}";

    /** The key of the message: Prompt NTLM requires Basic Auth to be enabled. */
    public static final String ERRORS_spnego_prompt_ntlm_requires_basic = "{errors.spnego_prompt_ntlm_requires_basic}";

    /** The key of the message: Enter at most 100 lines in the form key=value. A key may contain only letters, digits, underscore, dot and hyphen (up to 64 characters). A value may have up to 1000 characters and no control characters. */
    public static final String ERRORS_invalid_theme_settings = "{errors.invalid_theme_settings}";

    /** The key of the message: A permission entry must not have a space after (allow) or (deny), or before the user, group or role name. Write it as {0} or {1}. If the entry was saved by an earlier version of Fess, enter it again. */
    public static final String ERRORS_invalid_permission_spacing = "{errors.invalid_permission_spacing}";

    /** The key of the message: A permission entry must be written with half-width characters. Write it as {0} or {1}. */
    public static final String ERRORS_invalid_permission_fullwidth = "{errors.invalid_permission_fullwidth}";

    /** The key of the message: A permission entry must not start with an invisible character (such as a zero-width space or a byte order mark), or have one right after (allow) or (deny). Delete it and write the entry as {0} or {1}. */
    public static final String ERRORS_invalid_permission_invisible = "{errors.invalid_permission_invisible}";

    /** The key of the message: The permissions of an elevate word cannot have a (deny) entry, because suggest cannot hide a word from a denied user. Remove the (deny) entry. */
    public static final String ERRORS_elevate_word_deny_permission = "{errors.elevate_word_deny_permission}";

    /** The key of the message: Failed to upload theme: {0} */
    public static final String ERRORS_failed_to_upload_theme = "{errors.failed_to_upload_theme}";

    /** The key of the message: Failed to delete theme: {0} */
    public static final String ERRORS_failed_to_delete_theme = "{errors.failed_to_delete_theme}";

    /** The key of the message: Failed to install theme: {0} */
    public static final String ERRORS_failed_to_install_theme = "{errors.failed_to_install_theme}";

    /** The key of the message: {0} is the active default theme and cannot be deleted */
    public static final String ERRORS_theme_is_active = "{errors.theme_is_active}";

    /** The key of the message: {0} is the built-in theme and cannot be deleted */
    public static final String ERRORS_theme_is_builtin = "{errors.theme_is_builtin}";

    /** The key of the message: Invalid theme name: {0} */
    public static final String ERRORS_theme_name_invalid = "{errors.theme_name_invalid}";

    /** The key of the message: Theme not found: {0} */
    public static final String ERRORS_theme_not_found = "{errors.theme_not_found}";

    /** The key of the message: Failed to change the default theme */
    public static final String ERRORS_failed_to_change_default_theme = "{errors.failed_to_change_default_theme}";

    /** The key of the message: Failed to reload the theme registry */
    public static final String ERRORS_failed_to_reload_theme = "{errors.failed_to_reload_theme}";

    /** The key of the message: Theme archive is too large: {1} bytes exceeds the configured limit of {0} bytes. */
    public static final String ERRORS_theme_upload_too_large = "{errors.theme_upload_too_large}";

    /** The key of the message: theme.yml could not be parsed. */
    public static final String ERRORS_theme_manifest_parse_failed = "{errors.theme_manifest_parse_failed}";

    /** The key of the message: theme.yml is empty. */
    public static final String ERRORS_theme_manifest_empty = "{errors.theme_manifest_empty}";

    /** The key of the message: theme.yml root must be a YAML mapping. */
    public static final String ERRORS_theme_manifest_not_mapping = "{errors.theme_manifest_not_mapping}";

    /** The key of the message: A field in theme.yml exceeds the maximum allowed length. */
    public static final String ERRORS_theme_manifest_field_too_long = "{errors.theme_manifest_field_too_long}";

    /** The key of the message: Unsupported apiVersion in theme.yml. */
    public static final String ERRORS_theme_manifest_unsupported_api_version = "{errors.theme_manifest_unsupported_api_version}";

    /** The key of the message: Unsupported kind in theme.yml. */
    public static final String ERRORS_theme_manifest_unsupported_kind = "{errors.theme_manifest_unsupported_kind}";

    /** The key of the message: Invalid theme name in theme.yml. */
    public static final String ERRORS_theme_manifest_invalid_name = "{errors.theme_manifest_invalid_name}";

    /** The key of the message: displayName is required in theme.yml. */
    public static final String ERRORS_theme_manifest_display_name_required = "{errors.theme_manifest_display_name_required}";

    /** The key of the message: Invalid version in theme.yml (expected SemVer). */
    public static final String ERRORS_theme_manifest_invalid_version = "{errors.theme_manifest_invalid_version}";

    /** The key of the message: entry in theme.yml must be a relative path inside the theme. */
    public static final String ERRORS_theme_manifest_unsafe_entry = "{errors.theme_manifest_unsafe_entry}";

    /** The key of the message: The extracted size of the theme archive exceeds the allowed limit. */
    public static final String ERRORS_theme_install_size_limit = "{errors.theme_install_size_limit}";

    /** The key of the message: The theme archive contains too many entries. */
    public static final String ERRORS_theme_install_entry_limit = "{errors.theme_install_entry_limit}";

    /** The key of the message: A file in the theme archive has an excessive compression ratio. */
    public static final String ERRORS_theme_install_ratio_limit = "{errors.theme_install_ratio_limit}";

    /** The key of the message: The theme archive was rejected because its cumulative compression ratio indicates a zip bomb. */
    public static final String ERRORS_theme_install_zip_bomb_ratio = "{errors.theme_install_zip_bomb_ratio}";

    /** The key of the message: This theme requires a newer version of Fess than this server. */
    public static final String ERRORS_theme_incompatible_fess_version = "{errors.theme_incompatible_fess_version}";

    /** The key of the message: Failed to generate related queries: {0} */
    public static final String ERRORS_failed_to_generate_related_query = "{errors.failed_to_generate_related_query}";

    /** The key of the message: Related queries cannot be generated because the search log or user info is disabled. */
    public static final String ERRORS_related_query_generation_disabled = "{errors.related_query_generation_disabled}";

    /** The key of the message: Related queries are already being generated. */
    public static final String ERRORS_related_query_generation_in_progress = "{errors.related_query_generation_in_progress}";

    /** The key of the message: Enter a tag name of 1 to {0} characters without control characters. */
    public static final String ERRORS_tagtype_invalid_name = "{errors.tagtype_invalid_name}";

    /** The key of the message: A tag can have up to {0} paths. */
    public static final String ERRORS_tagtype_too_many_paths = "{errors.tagtype_too_many_paths}";

    /** The key of the message: A tag with the same name and owner already exists. */
    public static final String ERRORS_tagtype_already_exists = "{errors.tagtype_already_exists}";

    /** The key of the message: The tag was changed by someone else. Reload it and try again. */
    public static final String ERRORS_tagtype_changed_concurrently = "{errors.tagtype_changed_concurrently}";

    /** The key of the message: too many tags: a user can have up to {0} tags */
    public static final String ERRORS_tagtype_too_many_tags = "{errors.tagtype_too_many_tags}";

    /** The key of the message: The user was changed by someone else. Reload it and try again. */
    public static final String ERRORS_user_changed_concurrently = "{errors.user_changed_concurrently}";

    /** The key of the message: The setting was changed by someone else. Reload it and try again. */
    public static final String ERRORS_setting_changed_concurrently = "{errors.setting_changed_concurrently}";

    /** The key of the message: The regular expression after "regex:" is invalid: {0} */
    public static final String ERRORS_relatedcontent_invalid_regex = "{errors.relatedcontent_invalid_regex}";

    /** The key of the message: The stored password could not be decrypted with the current app.cipher.key. Enter the password again. */
    public static final String ERRORS_could_not_decrypt_password = "{errors.could_not_decrypt_password}";

    /** The key of the message: {0} is required. */
    public static final String ERRORS_property_required = "{errors.property_required}";

    /** The key of the message: {0} must be an integer. */
    public static final String ERRORS_property_type_integer = "{errors.property_type_integer}";

    /** The key of the message: {0} must be a long. */
    public static final String ERRORS_property_type_long = "{errors.property_type_long}";

    /** The key of the message: {0} must be a float. */
    public static final String ERRORS_property_type_float = "{errors.property_type_float}";

    /** The key of the message: {0} must be a double. */
    public static final String ERRORS_property_type_double = "{errors.property_type_double}";

    /** The key of the message: {0} must be a date. */
    public static final String ERRORS_property_type_date = "{errors.property_type_date}";

    /** The key of the message: {0} must be an array. */
    public static final String ERRORS_property_type_array = "{errors.property_type_array}";

    /** The key of the message: Failed to upload {0}. */
    public static final String ERRORS_storage_file_upload_failure = "{errors.storage_file_upload_failure}";

    /** The key of the message: The target file does not exist in the storage. */
    public static final String ERRORS_storage_file_not_found = "{errors.storage_file_not_found}";

    /** The key of the message: Failed to download {0}. */
    public static final String ERRORS_storage_file_download_failure = "{errors.storage_file_download_failure}";

    /** The key of the message: Storage Access Error: {0} */
    public static final String ERRORS_storage_access_error = "{errors.storage_access_error}";

    /** The key of the message: Please specify a file to upload. */
    public static final String ERRORS_storage_no_upload_file = "{errors.storage_no_upload_file}";

    /** The key of the message: The directory name is invalid. */
    public static final String ERRORS_storage_directory_name_is_invalid = "{errors.storage_directory_name_is_invalid}";

    /** The key of the message: Failed to update tags of {0}. */
    public static final String ERRORS_storage_tags_update_failure = "{errors.storage_tags_update_failure}";

    /** The key of the message: Updated parameters. */
    public static final String SUCCESS_update_crawler_params = "{success.update_crawler_params}";

    /** The key of the message: Started a process to delete documents from an index. */
    public static final String SUCCESS_delete_doc_from_index = "{success.delete_doc_from_index}";

    /** The key of the message: Deleted session data. */
    public static final String SUCCESS_crawling_info_delete_all = "{success.crawling_info_delete_all}";

    /** The key of the message: Started a crawl process. */
    public static final String SUCCESS_start_crawl_process = "{success.start_crawl_process}";

    /** The key of the message: Created a crawling config {0}. */
    public static final String SUCCESS_create_crawling_config_at_wizard = "{success.create_crawling_config_at_wizard}";

    /** The key of the message: Deleted failure URLs. */
    public static final String SUCCESS_failure_url_delete_all = "{success.failure_url_delete_all}";

    /** The key of the message: Deleted {0} file. */
    public static final String SUCCESS_delete_file = "{success.delete_file}";

    /** The key of the message: Started a job: {0}. */
    public static final String SUCCESS_job_started = "{success.job_started}";

    /** The key of the message: Stopped a job: {0}. */
    public static final String SUCCESS_job_stopped = "{success.job_stopped}";

    /** The key of the message: Uploaded a synonym file. */
    public static final String SUCCESS_upload_synonym_file = "{success.upload_synonym_file}";

    /** The key of the message: Uploaded a protwords file. */
    public static final String SUCCESS_upload_protwords_file = "{success.upload_protwords_file}";

    /** The key of the message: Uploaded a stopwords file. */
    public static final String SUCCESS_upload_stopwords_file = "{success.upload_stopwords_file}";

    /** The key of the message: Uploaded a stemmer override file. */
    public static final String SUCCESS_upload_stemmeroverride_file = "{success.upload_stemmeroverride_file}";

    /** The key of the message: Uploaded a Kuromoji file. */
    public static final String SUCCESS_upload_kuromoji_file = "{success.upload_kuromoji_file}";

    /** The key of the message: Uploaded an elevate word file. */
    public static final String SUCCESS_upload_elevate_word = "{success.upload_elevate_word}";

    /** The key of the message: Uploaded a bad word file. */
    public static final String SUCCESS_upload_bad_word = "{success.upload_bad_word}";

    /** The key of the message: Uploaded a mapping file. */
    public static final String SUCCESS_upload_mapping_file = "{success.upload_mapping_file}";

    /** The key of the message: Sent a test mail. */
    public static final String SUCCESS_send_testmail = "{success.send_testmail}";

    /** The key of the message: Deleted job logs. */
    public static final String SUCCESS_job_log_delete_all = "{success.job_log_delete_all}";

    /** The key of the message: Changed your password. */
    public static final String SUCCESS_changed_password = "{success.changed_password}";

    /** The key of the message: Started a data update process. */
    public static final String SUCCESS_started_data_update = "{success.started_data_update}";

    /** The key of the message: Started re-indexing. */
    public static final String SUCCESS_reindex_started = "{success.reindex_started}";

    /** The key of the message: Started a bulk process. */
    public static final String SUCCESS_bulk_process_started = "{success.bulk_process_started}";

    /** The key of the message: Printed a thread dump to a log file. */
    public static final String SUCCESS_print_thread_dump = "{success.print_thread_dump}";

    /** The key of the message: Installing plugin {0}. */
    public static final String SUCCESS_install_plugin = "{success.install_plugin}";

    /** The key of the message: Deleting plugin {0}. */
    public static final String SUCCESS_delete_plugin = "{success.delete_plugin}";

    /** The key of the message: Uploaded {0}. */
    public static final String SUCCESS_upload_file_to_storage = "{success.upload_file_to_storage}";

    /** The key of the message: You have been logged out. */
    public static final String SUCCESS_sso_logout = "{success.sso_logout}";

    /** The key of the message: Updated tags of {0}. */
    public static final String SUCCESS_update_storage_tags = "{success.update_storage_tags}";

    /** The key of the message: Theme uploaded: {0} */
    public static final String SUCCESS_upload_theme = "{success.upload_theme}";

    /** The key of the message: Theme installed: {0} {1} */
    public static final String SUCCESS_install_theme = "{success.install_theme}";

    /** The key of the message: Theme deleted: {0} */
    public static final String SUCCESS_delete_theme = "{success.delete_theme}";

    /** The key of the message: Default theme changed to {0} */
    public static final String SUCCESS_change_default_theme = "{success.change_default_theme}";

    /** The key of the message: Default theme cleared */
    public static final String SUCCESS_clear_default_theme = "{success.clear_default_theme}";

    /** The key of the message: Theme registry reloaded */
    public static final String SUCCESS_reload_theme = "{success.reload_theme}";

    /** The key of the message: Generated {0} related queries ({1} existing terms skipped). */
    public static final String SUCCESS_related_query_generated = "{success.related_query_generated}";

    /** The key of the message: Created the data. */
    public static final String SUCCESS_crud_create_crud_table = "{success.crud_create_crud_table}";

    /** The key of the message: Updated the data. */
    public static final String SUCCESS_crud_update_crud_table = "{success.crud_update_crud_table}";

    /** The key of the message: Deleted the data. */
    public static final String SUCCESS_crud_delete_crud_table = "{success.crud_delete_crud_table}";

    /**
     * Add the created action message for the key 'errors.header' with parameters.
     * <pre>
     * message: &lt;ul class="has-error" role="alert"&gt;
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsHeader(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_HEADER));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.footer' with parameters.
     * <pre>
     * message: &lt;/ul&gt;
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsFooter(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_FOOTER));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.prefix' with parameters.
     * <pre>
     * message: &lt;li&gt;&lt;i class="fa fa-exclamation-circle"&gt;&lt;/i&gt;
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsPrefix(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_PREFIX));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.suffix' with parameters.
     * <pre>
     * message: &lt;/li&gt;
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsSuffix(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_SUFFIX));
        return this;
    }

    /**
     * Add the created action message for the key 'constraints.AssertFalse.message' with parameters.
     * <pre>
     * message: {item} must be false.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addConstraintsAssertFalseMessage(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(CONSTRAINTS_AssertFalse_MESSAGE));
        return this;
    }

    /**
     * Add the created action message for the key 'constraints.AssertTrue.message' with parameters.
     * <pre>
     * message: {item} must be true.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addConstraintsAssertTrueMessage(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(CONSTRAINTS_AssertTrue_MESSAGE));
        return this;
    }

    /**
     * Add the created action message for the key 'constraints.DecimalMax.message' with parameters.
     * <pre>
     * message: {item} must be less than {value}.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param value The parameter value for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addConstraintsDecimalMaxMessage(String property, String value) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(CONSTRAINTS_DecimalMax_MESSAGE, value));
        return this;
    }

    /**
     * Add the created action message for the key 'constraints.DecimalMin.message' with parameters.
     * <pre>
     * message: {item} must be greater than {value}.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param value The parameter value for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addConstraintsDecimalMinMessage(String property, String value) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(CONSTRAINTS_DecimalMin_MESSAGE, value));
        return this;
    }

    /**
     * Add the created action message for the key 'constraints.Digits.message' with parameters.
     * <pre>
     * message: {item} must be a number. (expected: &lt;number&gt;.&lt;number&gt;)
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addConstraintsDigitsMessage(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(CONSTRAINTS_Digits_MESSAGE));
        return this;
    }

    /**
     * Add the created action message for the key 'constraints.Future.message' with parameters.
     * <pre>
     * message: {item} must be a future value.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addConstraintsFutureMessage(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(CONSTRAINTS_Future_MESSAGE));
        return this;
    }

    /**
     * Add the created action message for the key 'constraints.Max.message' with parameters.
     * <pre>
     * message: {item} must be less than or equal to {value}.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param value The parameter value for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addConstraintsMaxMessage(String property, String value) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(CONSTRAINTS_Max_MESSAGE, value));
        return this;
    }

    /**
     * Add the created action message for the key 'constraints.Min.message' with parameters.
     * <pre>
     * message: {item} must be greater than or equal to {value}.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param value The parameter value for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addConstraintsMinMessage(String property, String value) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(CONSTRAINTS_Min_MESSAGE, value));
        return this;
    }

    /**
     * Add the created action message for the key 'constraints.NotNull.message' with parameters.
     * <pre>
     * message: {item} is required.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addConstraintsNotNullMessage(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(CONSTRAINTS_NotNull_MESSAGE));
        return this;
    }

    /**
     * Add the created action message for the key 'constraints.Null.message' with parameters.
     * <pre>
     * message: {item} must be null.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addConstraintsNullMessage(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(CONSTRAINTS_Null_MESSAGE));
        return this;
    }

    /**
     * Add the created action message for the key 'constraints.Past.message' with parameters.
     * <pre>
     * message: {item} must be a past value.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addConstraintsPastMessage(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(CONSTRAINTS_Past_MESSAGE));
        return this;
    }

    /**
     * Add the created action message for the key 'constraints.Pattern.message' with parameters.
     * <pre>
     * message: {item} does not match "{regexp}".
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param regexp The parameter regexp for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addConstraintsPatternMessage(String property, String regexp) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(CONSTRAINTS_Pattern_MESSAGE, regexp));
        return this;
    }

    /**
     * Add the created action message for the key 'constraints.Size.message' with parameters.
     * <pre>
     * message: The size of {item} must be between {min} and {max}.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param min The parameter min for message. (NotNull)
     * @param max The parameter max for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addConstraintsSizeMessage(String property, String min, String max) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(CONSTRAINTS_Size_MESSAGE, min, max));
        return this;
    }

    /**
     * Add the created action message for the key 'constraints.CreditCardNumber.message' with parameters.
     * <pre>
     * message: {item} is an invalid credit card number.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addConstraintsCreditCardNumberMessage(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(CONSTRAINTS_CreditCardNumber_MESSAGE));
        return this;
    }

    /**
     * Add the created action message for the key 'constraints.EAN.message' with parameters.
     * <pre>
     * message: {item} is an invalid {type} barcode.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param type The parameter type for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addConstraintsEanMessage(String property, String type) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(CONSTRAINTS_EAN_MESSAGE, type));
        return this;
    }

    /**
     * Add the created action message for the key 'constraints.Email.message' with parameters.
     * <pre>
     * message: {item} is not a valid email address.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addConstraintsEmailMessage(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(CONSTRAINTS_Email_MESSAGE));
        return this;
    }

    /**
     * Add the created action message for the key 'constraints.Length.message' with parameters.
     * <pre>
     * message: The length of {item} must be between {min} and {max}.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param min The parameter min for message. (NotNull)
     * @param max The parameter max for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addConstraintsLengthMessage(String property, String min, String max) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(CONSTRAINTS_Length_MESSAGE, min, max));
        return this;
    }

    /**
     * Add the created action message for the key 'constraints.LuhnCheck.message' with parameters.
     * <pre>
     * message: The Luhn Modulo 11 checksum of {value} is incorrect.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param value The parameter value for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addConstraintsLuhnCheckMessage(String property, String value) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(CONSTRAINTS_LuhnCheck_MESSAGE, value));
        return this;
    }

    /**
     * Add the created action message for the key 'constraints.Mod10Check.message' with parameters.
     * <pre>
     * message: The Modulo 10 checksum of {value} is incorrect.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param value The parameter value for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addConstraintsMod10CheckMessage(String property, String value) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(CONSTRAINTS_Mod10Check_MESSAGE, value));
        return this;
    }

    /**
     * Add the created action message for the key 'constraints.Mod11Check.message' with parameters.
     * <pre>
     * message: The Modulo 11 checksum of {value} is incorrect.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param value The parameter value for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addConstraintsMod11CheckMessage(String property, String value) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(CONSTRAINTS_Mod11Check_MESSAGE, value));
        return this;
    }

    /**
     * Add the created action message for the key 'constraints.ModCheck.message' with parameters.
     * <pre>
     * message: The {modType} checksum of {value} is incorrect.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param modType The parameter modType for message. (NotNull)
     * @param value The parameter value for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addConstraintsModCheckMessage(String property, String modType, String value) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(CONSTRAINTS_ModCheck_MESSAGE, modType, value));
        return this;
    }

    /**
     * Add the created action message for the key 'constraints.NotBlank.message' with parameters.
     * <pre>
     * message: {item} is required.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addConstraintsNotBlankMessage(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(CONSTRAINTS_NotBlank_MESSAGE));
        return this;
    }

    /**
     * Add the created action message for the key 'constraints.NotEmpty.message' with parameters.
     * <pre>
     * message: {item} is required.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addConstraintsNotEmptyMessage(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(CONSTRAINTS_NotEmpty_MESSAGE));
        return this;
    }

    /**
     * Add the created action message for the key 'constraints.ParametersScriptAssert.message' with parameters.
     * <pre>
     * message: The script expression "{script}" is not true.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param script The parameter script for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addConstraintsParametersScriptAssertMessage(String property, String script) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(CONSTRAINTS_ParametersScriptAssert_MESSAGE, script));
        return this;
    }

    /**
     * Add the created action message for the key 'constraints.Range.message' with parameters.
     * <pre>
     * message: {item} must be between {min} and {max}.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param min The parameter min for message. (NotNull)
     * @param max The parameter max for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addConstraintsRangeMessage(String property, String min, String max) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(CONSTRAINTS_Range_MESSAGE, min, max));
        return this;
    }

    /**
     * Add the created action message for the key 'constraints.SafeHtml.message' with parameters.
     * <pre>
     * message: {item} contains unsafe HTML content.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addConstraintsSafeHtmlMessage(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(CONSTRAINTS_SafeHtml_MESSAGE));
        return this;
    }

    /**
     * Add the created action message for the key 'constraints.ScriptAssert.message' with parameters.
     * <pre>
     * message: The script expression "{script}" is not true.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param script The parameter script for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addConstraintsScriptAssertMessage(String property, String script) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(CONSTRAINTS_ScriptAssert_MESSAGE, script));
        return this;
    }

    /**
     * Add the created action message for the key 'constraints.URL.message' with parameters.
     * <pre>
     * message: {item} is not a valid URL.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addConstraintsUrlMessage(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(CONSTRAINTS_URL_MESSAGE));
        return this;
    }

    /**
     * Add the created action message for the key 'constraints.Required.message' with parameters.
     * <pre>
     * message: {item} is required.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addConstraintsRequiredMessage(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(CONSTRAINTS_Required_MESSAGE));
        return this;
    }

    /**
     * Add the created action message for the key 'constraints.TypeInteger.message' with parameters.
     * <pre>
     * message: {item} must be a number.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addConstraintsTypeIntegerMessage(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(CONSTRAINTS_TypeInteger_MESSAGE));
        return this;
    }

    /**
     * Add the created action message for the key 'constraints.TypeLong.message' with parameters.
     * <pre>
     * message: {item} must be a number.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addConstraintsTypeLongMessage(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(CONSTRAINTS_TypeLong_MESSAGE));
        return this;
    }

    /**
     * Add the created action message for the key 'constraints.TypeFloat.message' with parameters.
     * <pre>
     * message: {item} must be a number.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addConstraintsTypeFloatMessage(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(CONSTRAINTS_TypeFloat_MESSAGE));
        return this;
    }

    /**
     * Add the created action message for the key 'constraints.TypeDouble.message' with parameters.
     * <pre>
     * message: {item} must be a number.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addConstraintsTypeDoubleMessage(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(CONSTRAINTS_TypeDouble_MESSAGE));
        return this;
    }

    /**
     * Add the created action message for the key 'constraints.TypeAny.message' with parameters.
     * <pre>
     * message: {item} cannot be converted to {propertyType}.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param propertyType The parameter propertyType for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addConstraintsTypeAnyMessage(String property, String propertyType) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(CONSTRAINTS_TypeAny_MESSAGE, propertyType));
        return this;
    }

    /**
     * Add the created action message for the key 'constraints.UriType.message' with parameters.
     * <pre>
     * message: {item} has an unrecognized URI.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addConstraintsUriTypeMessage(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(CONSTRAINTS_UriType_MESSAGE));
        return this;
    }

    /**
     * Add the created action message for the key 'constraints.CronExpression.message' with parameters.
     * <pre>
     * message: {item} is not a valid CRON expression.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addConstraintsCronExpressionMessage(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(CONSTRAINTS_CronExpression_MESSAGE));
        return this;
    }

    /**
     * Add the created action message for the key 'constraints.RegexPattern.message' with parameters.
     * <pre>
     * message: {item} has an invalid regular expression.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addConstraintsRegexPatternMessage(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(CONSTRAINTS_RegexPattern_MESSAGE));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.login.failure' with parameters.
     * <pre>
     * message: Login failed.
     * comment:
     * /- - - - - - - - - - - - - - - - - - - - - - - - - - - - -
     * five framework-embedded messages (don't change key names)
     * - - - - - - - - - -/
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsLoginFailure(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_LOGIN_FAILURE));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.app.illegal.transition' with parameters.
     * <pre>
     * message: Illegal transition. Please try again.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsAppIllegalTransition(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_APP_ILLEGAL_TRANSITION));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.app.db.already.deleted' with parameters.
     * <pre>
     * message: It may have been deleted by another process. Please try again.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsAppDbAlreadyDeleted(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_APP_DB_ALREADY_DELETED));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.app.db.already.updated' with parameters.
     * <pre>
     * message: It may have been updated by another process. Please try again.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsAppDbAlreadyUpdated(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_APP_DB_ALREADY_UPDATED));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.app.db.already.exists' with parameters.
     * <pre>
     * message: The data already exists. Please try again.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsAppDbAlreadyExists(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_APP_DB_ALREADY_EXISTS));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.app.double.submit.request' with parameters.
     * <pre>
     * message: It may have been processed before this request. Please try again.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsAppDoubleSubmitRequest(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_APP_DOUBLE_SUBMIT_REQUEST));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.login_error' with parameters.
     * <pre>
     * message: Invalid username or password.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsLoginError(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_login_error));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.sso_login_error' with parameters.
     * <pre>
     * message: SSO login process failed.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsSsoLoginError(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_sso_login_error));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.sso_logout_error' with parameters.
     * <pre>
     * message: SSO logout process failed. You may still be signed in to the identity provider.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsSsoLogoutError(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_sso_logout_error));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.search_engine_unavailable' with parameters.
     * <pre>
     * message: The search engine is not available. Please try again later.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsSearchEngineUnavailable(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_search_engine_unavailable));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.could_not_find_log_file' with parameters.
     * <pre>
     * message: Could not find {0}.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsCouldNotFindLogFile(String property, String arg0) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_could_not_find_log_file, arg0));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.failed_to_start_crawl_process' with parameters.
     * <pre>
     * message: Failed to start a crawl process.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsFailedToStartCrawlProcess(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_failed_to_start_crawl_process));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.failed_to_create_crawling_config_at_wizard' with parameters.
     * <pre>
     * message: Failed to create a crawling config at a wizard.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsFailedToCreateCrawlingConfigAtWizard(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_failed_to_create_crawling_config_at_wizard));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.not_found_on_file_system' with parameters.
     * <pre>
     * message: Not found. Cause: {0}
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsNotFoundOnFileSystem(String property, String arg0) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_not_found_on_file_system, arg0));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.could_not_open_on_system' with parameters.
     * <pre>
     * message: Could not open {0}.&lt;br&gt;Please check if the file is associated with an application.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsCouldNotOpenOnSystem(String property, String arg0) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_could_not_open_on_system, arg0));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.result_size_exceeded' with parameters.
     * <pre>
     * message: No more results can be displayed.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsResultSizeExceeded(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_result_size_exceeded));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.invalid_start_position' with parameters.
     * <pre>
     * message: The start position must be 0 or greater.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsInvalidStartPosition(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_invalid_start_position));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.invalid_offset' with parameters.
     * <pre>
     * message: The offset must be 0 or greater.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsInvalidOffset(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_invalid_offset));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.invalid_page_size' with parameters.
     * <pre>
     * message: num must be positive, got: {0}
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsInvalidPageSize(String property, String arg0) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_invalid_page_size, arg0));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.invalid_facet_number' with parameters.
     * <pre>
     * message: facet.size and facet.minDocCount must be integers
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsInvalidFacetNumber(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_invalid_facet_number));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.invalid_facet_size' with parameters.
     * <pre>
     * message: facet.size must be positive, got: {0}
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsInvalidFacetSize(String property, String arg0) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_invalid_facet_size, arg0));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.param_too_long' with parameters.
     * <pre>
     * message: {0} exceeds the maximum length of {1}
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @param arg1 The parameter arg1 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsParamTooLong(String property, String arg0, String arg1) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_param_too_long, arg0, arg1));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.param_too_many_values' with parameters.
     * <pre>
     * message: {0} exceeds the maximum number of values: {1}
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @param arg1 The parameter arg1 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsParamTooManyValues(String property, String arg0, String arg1) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_param_too_many_values, arg0, arg1));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.param_too_many_names' with parameters.
     * <pre>
     * message: {0} exceeds the maximum number of distinct names: {1}
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @param arg1 The parameter arg1 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsParamTooManyNames(String property, String arg0, String arg1) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_param_too_many_names, arg0, arg1));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.failed_to_delete_file' with parameters.
     * <pre>
     * message: Failed to delete the file {0}.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsFailedToDeleteFile(String property, String arg0) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_failed_to_delete_file, arg0));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.docid_not_found' with parameters.
     * <pre>
     * message: Doc ID is not found. Cause: {0}
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsDocidNotFound(String property, String arg0) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_docid_not_found, arg0));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.document_not_found' with parameters.
     * <pre>
     * message: The URL for the document ID is not found. Cause: {0}
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsDocumentNotFound(String property, String arg0) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_document_not_found, arg0));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.not_load_from_server' with parameters.
     * <pre>
     * message: Could not load from this server. Cause: {0}
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsNotLoadFromServer(String property, String arg0) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_not_load_from_server, arg0));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.failed_to_start_job' with parameters.
     * <pre>
     * message: Failed to start a job: {0}.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsFailedToStartJob(String property, String arg0) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_failed_to_start_job, arg0));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.failed_to_stop_job' with parameters.
     * <pre>
     * message: Failed to stop a job: {0}.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsFailedToStopJob(String property, String arg0) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_failed_to_stop_job, arg0));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.failed_to_download_synonym_file' with parameters.
     * <pre>
     * message: Failed to download a synonym file.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsFailedToDownloadSynonymFile(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_failed_to_download_synonym_file));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.failed_to_upload_synonym_file' with parameters.
     * <pre>
     * message: Failed to upload a synonym file.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsFailedToUploadSynonymFile(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_failed_to_upload_synonym_file));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.failed_to_download_stemmeroverride_file' with parameters.
     * <pre>
     * message: Failed to download a stemmer override file.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsFailedToDownloadStemmeroverrideFile(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_failed_to_download_stemmeroverride_file));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.failed_to_upload_stemmeroverride_file' with parameters.
     * <pre>
     * message: Failed to upload a stemmer override file.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsFailedToUploadStemmeroverrideFile(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_failed_to_upload_stemmeroverride_file));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.failed_to_download_kuromoji_file' with parameters.
     * <pre>
     * message: Failed to download a Kuromoji file.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsFailedToDownloadKuromojiFile(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_failed_to_download_kuromoji_file));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.failed_to_upload_kuromoji_file' with parameters.
     * <pre>
     * message: Failed to upload a Kuromoji file.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsFailedToUploadKuromojiFile(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_failed_to_upload_kuromoji_file));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.failed_to_download_protwords_file' with parameters.
     * <pre>
     * message: Failed to download a protwords file.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsFailedToDownloadProtwordsFile(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_failed_to_download_protwords_file));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.failed_to_upload_protwords_file' with parameters.
     * <pre>
     * message: Failed to upload a protwords file.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsFailedToUploadProtwordsFile(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_failed_to_upload_protwords_file));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.failed_to_download_stopwords_file' with parameters.
     * <pre>
     * message: Failed to download a stopwords file.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsFailedToDownloadStopwordsFile(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_failed_to_download_stopwords_file));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.failed_to_upload_stopwords_file' with parameters.
     * <pre>
     * message: Failed to upload a stopwords file.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsFailedToUploadStopwordsFile(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_failed_to_upload_stopwords_file));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.failed_to_download_elevate_file' with parameters.
     * <pre>
     * message: Failed to download an elevate word file.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsFailedToDownloadElevateFile(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_failed_to_download_elevate_file));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.failed_to_upload_elevate_file' with parameters.
     * <pre>
     * message: Failed to upload an elevate word file.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsFailedToUploadElevateFile(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_failed_to_upload_elevate_file));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.failed_to_download_badword_file' with parameters.
     * <pre>
     * message: Failed to download a bad word file.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsFailedToDownloadBadwordFile(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_failed_to_download_badword_file));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.failed_to_upload_badword_file' with parameters.
     * <pre>
     * message: Failed to upload a bad word file.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsFailedToUploadBadwordFile(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_failed_to_upload_badword_file));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.failed_to_download_mapping_file' with parameters.
     * <pre>
     * message: Failed to download a mapping file.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsFailedToDownloadMappingFile(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_failed_to_download_mapping_file));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.failed_to_upload_mapping_file' with parameters.
     * <pre>
     * message: Failed to upload a mapping file.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsFailedToUploadMappingFile(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_failed_to_upload_mapping_file));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.invalid_kuromoji_token' with parameters.
     * <pre>
     * message: {0} is invalid as a token.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsInvalidKuromojiToken(String property, String arg0) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_invalid_kuromoji_token, arg0));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.invalid_kuromoji_segmentation' with parameters.
     * <pre>
     * message: The number of segmentation for {0} and {1} is different.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @param arg1 The parameter arg1 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsInvalidKuromojiSegmentation(String property, String arg0, String arg1) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_invalid_kuromoji_segmentation, arg0, arg1));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.invalid_kuromoji_segmentation_token' with parameters.
     * <pre>
     * message: The segmentation {0} does not match the token {1}.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @param arg1 The parameter arg1 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsInvalidKuromojiSegmentationToken(String property, String arg0, String arg1) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_invalid_kuromoji_segmentation_token, arg0, arg1));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.invalid_dictionary_line' with parameters.
     * <pre>
     * message: Line {0} of the file cannot be loaded by the search engine. Check its format, and whether it repeats an earlier line.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsInvalidDictionaryLine(String property, String arg0) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_invalid_dictionary_line, arg0));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.duplicate_kuromoji_token' with parameters.
     * <pre>
     * message: {0} is already registered as a token.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsDuplicateKuromojiToken(String property, String arg0) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_duplicate_kuromoji_token, arg0));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.duplicate_char_mapping_input' with parameters.
     * <pre>
     * message: {0} is already registered as an input.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsDuplicateCharMappingInput(String property, String arg0) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_duplicate_char_mapping_input, arg0));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.invalid_str_is_included' with parameters.
     * <pre>
     * message: {1} is invalid for {0}.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @param arg1 The parameter arg1 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsInvalidStrIsIncluded(String property, String arg0, String arg1) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_invalid_str_is_included, arg0, arg1));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.invalid_role_or_group_id' with parameters.
     * <pre>
     * message: {0} is not a registered role or group id. Use the id from the role or group list, not the name.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsInvalidRoleOrGroupId(String property, String arg0) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_invalid_role_or_group_id, arg0));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.blank_password' with parameters.
     * <pre>
     * message: Password is required.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsBlankPassword(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_blank_password));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.password_length' with parameters.
     * <pre>
     * message: Password must be at least {0} characters long.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsPasswordLength(String property, String arg0) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_password_length, arg0));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.password_too_long' with parameters.
     * <pre>
     * message: Password must be no longer than {0} bytes.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsPasswordTooLong(String property, String arg0) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_password_too_long, arg0));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.password_no_uppercase' with parameters.
     * <pre>
     * message: Password must contain at least one uppercase letter.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsPasswordNoUppercase(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_password_no_uppercase));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.password_no_lowercase' with parameters.
     * <pre>
     * message: Password must contain at least one lowercase letter.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsPasswordNoLowercase(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_password_no_lowercase));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.password_no_digit' with parameters.
     * <pre>
     * message: Password must contain at least one digit.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsPasswordNoDigit(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_password_no_digit));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.password_no_special_char' with parameters.
     * <pre>
     * message: Password must contain at least one special character.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsPasswordNoSpecialChar(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_password_no_special_char));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.password_is_blacklisted' with parameters.
     * <pre>
     * message: Password is not allowed. Please choose a different password.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsPasswordIsBlacklisted(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_password_is_blacklisted));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.invalid_confirm_password' with parameters.
     * <pre>
     * message: Does not match a confirmation password.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsInvalidConfirmPassword(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_invalid_confirm_password));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.cannot_delete_doc_because_of_running' with parameters.
     * <pre>
     * message: A crawler is running. You cannot delete documents.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsCannotDeleteDocBecauseOfRunning(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_cannot_delete_doc_because_of_running));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.failed_to_delete_doc_in_admin' with parameters.
     * <pre>
     * message: Failed to delete a document.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsFailedToDeleteDocInAdmin(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_failed_to_delete_doc_in_admin));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.failed_to_send_testmail' with parameters.
     * <pre>
     * message: Failed to send a test mail.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsFailedToSendTestmail(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_failed_to_send_testmail));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.invalid_query_unknown' with parameters.
     * <pre>
     * message: The specified query has an unknown condition.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsInvalidQueryUnknown(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_invalid_query_unknown));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.invalid_query_parse_error' with parameters.
     * <pre>
     * message: The given query is invalid.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsInvalidQueryParseError(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_invalid_query_parse_error));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.invalid_query_sort_value' with parameters.
     * <pre>
     * message: The specified sort {0} is invalid.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsInvalidQuerySortValue(String property, String arg0) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_invalid_query_sort_value, arg0));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.invalid_query_unsupported_sort_field' with parameters.
     * <pre>
     * message: The specified sort {0} is unsupported.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsInvalidQueryUnsupportedSortField(String property, String arg0) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_invalid_query_unsupported_sort_field, arg0));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.invalid_query_unsupported_sort_order' with parameters.
     * <pre>
     * message: The specified sort order {0} is unsupported.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsInvalidQueryUnsupportedSortOrder(String property, String arg0) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_invalid_query_unsupported_sort_order, arg0));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.invalid_query_unsupported_facet_field' with parameters.
     * <pre>
     * message: The specified facet {0} is unsupported.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsInvalidQueryUnsupportedFacetField(String property, String arg0) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_invalid_query_unsupported_facet_field, arg0));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.invalid_query_unsupported_track_total_hits' with parameters.
     * <pre>
     * message: The specified track_total_hits {0} is unsupported.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsInvalidQueryUnsupportedTrackTotalHits(String property, String arg0) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_invalid_query_unsupported_track_total_hits, arg0));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.invalid_query_cannot_process' with parameters.
     * <pre>
     * message: Could not process the specified query.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsInvalidQueryCannotProcess(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_invalid_query_cannot_process));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.invalid_query_result_window_exceeded' with parameters.
     * <pre>
     * message: Only the first {0} results can be retrieved (start position + page size). Go to an earlier page or narrow down the search.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsInvalidQueryResultWindowExceeded(String property, String arg0) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_invalid_query_result_window_exceeded, arg0));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.invalid_query_result_window_unknown' with parameters.
     * <pre>
     * message: The page is beyond the results that can be retrieved. Go to an earlier page or narrow down the search.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsInvalidQueryResultWindowUnknown(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_invalid_query_result_window_unknown));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.crud_invalid_mode' with parameters.
     * <pre>
     * message: The mode is incorrect. (not {0}, but {1})
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @param arg1 The parameter arg1 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsCrudInvalidMode(String property, String arg0, String arg1) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_crud_invalid_mode, arg0, arg1));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.crud_failed_to_create_instance' with parameters.
     * <pre>
     * message: Failed to create a new data.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsCrudFailedToCreateInstance(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_crud_failed_to_create_instance));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.crud_failed_to_create_crud_table' with parameters.
     * <pre>
     * message: Failed to create a new data. ({0})
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsCrudFailedToCreateCrudTable(String property, String arg0) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_crud_failed_to_create_crud_table, arg0));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.crud_failed_to_update_crud_table' with parameters.
     * <pre>
     * message: Failed to update the data. ({0})
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsCrudFailedToUpdateCrudTable(String property, String arg0) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_crud_failed_to_update_crud_table, arg0));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.crud_failed_to_delete_crud_table' with parameters.
     * <pre>
     * message: Failed to delete the data. ({0})
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsCrudFailedToDeleteCrudTable(String property, String arg0) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_crud_failed_to_delete_crud_table, arg0));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.crud_could_not_find_crud_table' with parameters.
     * <pre>
     * message: The data {0} is not found.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsCrudCouldNotFindCrudTable(String property, String arg0) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_crud_could_not_find_crud_table, arg0));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.file_url_not_editable' with parameters.
     * <pre>
     * message: A file system URL cannot be set or changed on this screen.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsFileUrlNotEditable(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_file_url_not_editable));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.could_not_find_backup_index' with parameters.
     * <pre>
     * message: Could not find any backup index.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsCouldNotFindBackupIndex(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_could_not_find_backup_index));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.no_user_for_changing_password' with parameters.
     * <pre>
     * message: The current password is not correct.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsNoUserForChangingPassword(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_no_user_for_changing_password));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.failed_to_change_password' with parameters.
     * <pre>
     * message: Failed to change your password.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsFailedToChangePassword(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_failed_to_change_password));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.unknown_version_for_upgrade' with parameters.
     * <pre>
     * message: Unknown version for upgrade.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsUnknownVersionForUpgrade(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_unknown_version_for_upgrade));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.failed_to_upgrade_from' with parameters.
     * <pre>
     * message: Failed to upgrade from {0}.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsFailedToUpgradeFrom(String property, String arg0) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_failed_to_upgrade_from, arg0));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.failed_to_reindex' with parameters.
     * <pre>
     * message: Failed to start re-indexing from {0} to {1}.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @param arg1 The parameter arg1 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsFailedToReindex(String property, String arg0, String arg1) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_failed_to_reindex, arg0, arg1));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.failed_to_rebuild_config_index' with parameters.
     * <pre>
     * message: Failed to rebuild config indices.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsFailedToRebuildConfigIndex(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_failed_to_rebuild_config_index));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.no_target_index_selected' with parameters.
     * <pre>
     * message: Please select at least one target index to rebuild.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsNoTargetIndexSelected(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_no_target_index_selected));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.operation_already_running' with parameters.
     * <pre>
     * message: The operation is already running on {0}.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsOperationAlreadyRunning(String property, String arg0) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_operation_already_running, arg0));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.read_only_during_rebuild' with parameters.
     * <pre>
     * message: Changes are not accepted while the configuration indices are being rebuilt. Try again after the rebuild finishes.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsReadOnlyDuringRebuild(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_read_only_during_rebuild));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.operation_while_jobs_running' with parameters.
     * <pre>
     * message: The operation was not started because jobs are running: {0}. Wait for them to finish, or stop them, and try again.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsOperationWhileJobsRunning(String property, String arg0) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_operation_while_jobs_running, arg0));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.failed_to_read_request_file' with parameters.
     * <pre>
     * message: Failed to read a request file: {0}
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsFailedToReadRequestFile(String property, String arg0) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_failed_to_read_request_file, arg0));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.invalid_header_for_request_file' with parameters.
     * <pre>
     * message: Invalid header line: {0}
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsInvalidHeaderForRequestFile(String property, String arg0) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_invalid_header_for_request_file, arg0));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.could_not_delete_logged_in_user' with parameters.
     * <pre>
     * message: You cannot delete a user who is logged in.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsCouldNotDeleteLoggedInUser(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_could_not_delete_logged_in_user));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.unauthorized_request' with parameters.
     * <pre>
     * message: Unauthorized request.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsUnauthorizedRequest(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_unauthorized_request));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.failed_to_print_thread_dump' with parameters.
     * <pre>
     * message: Failed to print a thread dump.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsFailedToPrintThreadDump(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_failed_to_print_thread_dump));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.file_is_not_supported' with parameters.
     * <pre>
     * message: {0} is not supported.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsFileIsNotSupported(String property, String arg0) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_file_is_not_supported, arg0));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.plugin_file_is_not_found' with parameters.
     * <pre>
     * message: {0} is not found.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsPluginFileIsNotFound(String property, String arg0) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_plugin_file_is_not_found, arg0));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.failed_to_install_plugin' with parameters.
     * <pre>
     * message: Failed to install {0}.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsFailedToInstallPlugin(String property, String arg0) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_failed_to_install_plugin, arg0));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.failed_to_find_plugins' with parameters.
     * <pre>
     * message: Could not find available plugins.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsFailedToFindPlugins(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_failed_to_find_plugins));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.failed_to_process_sso_request' with parameters.
     * <pre>
     * message: Failed to process a request: {0}
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsFailedToProcessSsoRequest(String property, String arg0) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_failed_to_process_sso_request, arg0));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.spnego_prompt_ntlm_requires_basic' with parameters.
     * <pre>
     * message: Prompt NTLM requires Basic Auth to be enabled.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsSpnegoPromptNtlmRequiresBasic(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_spnego_prompt_ntlm_requires_basic));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.invalid_theme_settings' with parameters.
     * <pre>
     * message: Enter at most 100 lines in the form key=value. A key may contain only letters, digits, underscore, dot and hyphen (up to 64 characters). A value may have up to 1000 characters and no control characters.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsInvalidThemeSettings(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_invalid_theme_settings));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.invalid_permission_spacing' with parameters.
     * <pre>
     * message: A permission entry must not have a space after (allow) or (deny), or before the user, group or role name. Write it as {0} or {1}. If the entry was saved by an earlier version of Fess, enter it again.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @param arg1 The parameter arg1 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsInvalidPermissionSpacing(String property, String arg0, String arg1) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_invalid_permission_spacing, arg0, arg1));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.invalid_permission_fullwidth' with parameters.
     * <pre>
     * message: A permission entry must be written with half-width characters. Write it as {0} or {1}.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @param arg1 The parameter arg1 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsInvalidPermissionFullwidth(String property, String arg0, String arg1) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_invalid_permission_fullwidth, arg0, arg1));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.invalid_permission_invisible' with parameters.
     * <pre>
     * message: A permission entry must not start with an invisible character (such as a zero-width space or a byte order mark), or have one right after (allow) or (deny). Delete it and write the entry as {0} or {1}.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @param arg1 The parameter arg1 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsInvalidPermissionInvisible(String property, String arg0, String arg1) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_invalid_permission_invisible, arg0, arg1));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.elevate_word_deny_permission' with parameters.
     * <pre>
     * message: The permissions of an elevate word cannot have a (deny) entry, because suggest cannot hide a word from a denied user. Remove the (deny) entry.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsElevateWordDenyPermission(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_elevate_word_deny_permission));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.failed_to_upload_theme' with parameters.
     * <pre>
     * message: Failed to upload theme: {0}
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsFailedToUploadTheme(String property, String arg0) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_failed_to_upload_theme, arg0));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.failed_to_delete_theme' with parameters.
     * <pre>
     * message: Failed to delete theme: {0}
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsFailedToDeleteTheme(String property, String arg0) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_failed_to_delete_theme, arg0));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.failed_to_install_theme' with parameters.
     * <pre>
     * message: Failed to install theme: {0}
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsFailedToInstallTheme(String property, String arg0) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_failed_to_install_theme, arg0));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.theme_is_active' with parameters.
     * <pre>
     * message: {0} is the active default theme and cannot be deleted
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsThemeIsActive(String property, String arg0) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_theme_is_active, arg0));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.theme_is_builtin' with parameters.
     * <pre>
     * message: {0} is the built-in theme and cannot be deleted
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsThemeIsBuiltin(String property, String arg0) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_theme_is_builtin, arg0));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.theme_name_invalid' with parameters.
     * <pre>
     * message: Invalid theme name: {0}
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsThemeNameInvalid(String property, String arg0) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_theme_name_invalid, arg0));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.theme_not_found' with parameters.
     * <pre>
     * message: Theme not found: {0}
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsThemeNotFound(String property, String arg0) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_theme_not_found, arg0));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.failed_to_change_default_theme' with parameters.
     * <pre>
     * message: Failed to change the default theme
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsFailedToChangeDefaultTheme(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_failed_to_change_default_theme));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.failed_to_reload_theme' with parameters.
     * <pre>
     * message: Failed to reload the theme registry
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsFailedToReloadTheme(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_failed_to_reload_theme));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.theme_upload_too_large' with parameters.
     * <pre>
     * message: Theme archive is too large: {1} bytes exceeds the configured limit of {0} bytes.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @param arg1 The parameter arg1 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsThemeUploadTooLarge(String property, String arg0, String arg1) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_theme_upload_too_large, arg0, arg1));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.theme_manifest_parse_failed' with parameters.
     * <pre>
     * message: theme.yml could not be parsed.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsThemeManifestParseFailed(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_theme_manifest_parse_failed));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.theme_manifest_empty' with parameters.
     * <pre>
     * message: theme.yml is empty.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsThemeManifestEmpty(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_theme_manifest_empty));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.theme_manifest_not_mapping' with parameters.
     * <pre>
     * message: theme.yml root must be a YAML mapping.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsThemeManifestNotMapping(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_theme_manifest_not_mapping));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.theme_manifest_field_too_long' with parameters.
     * <pre>
     * message: A field in theme.yml exceeds the maximum allowed length.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsThemeManifestFieldTooLong(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_theme_manifest_field_too_long));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.theme_manifest_unsupported_api_version' with parameters.
     * <pre>
     * message: Unsupported apiVersion in theme.yml.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsThemeManifestUnsupportedApiVersion(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_theme_manifest_unsupported_api_version));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.theme_manifest_unsupported_kind' with parameters.
     * <pre>
     * message: Unsupported kind in theme.yml.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsThemeManifestUnsupportedKind(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_theme_manifest_unsupported_kind));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.theme_manifest_invalid_name' with parameters.
     * <pre>
     * message: Invalid theme name in theme.yml.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsThemeManifestInvalidName(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_theme_manifest_invalid_name));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.theme_manifest_display_name_required' with parameters.
     * <pre>
     * message: displayName is required in theme.yml.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsThemeManifestDisplayNameRequired(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_theme_manifest_display_name_required));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.theme_manifest_invalid_version' with parameters.
     * <pre>
     * message: Invalid version in theme.yml (expected SemVer).
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsThemeManifestInvalidVersion(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_theme_manifest_invalid_version));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.theme_manifest_unsafe_entry' with parameters.
     * <pre>
     * message: entry in theme.yml must be a relative path inside the theme.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsThemeManifestUnsafeEntry(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_theme_manifest_unsafe_entry));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.theme_install_size_limit' with parameters.
     * <pre>
     * message: The extracted size of the theme archive exceeds the allowed limit.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsThemeInstallSizeLimit(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_theme_install_size_limit));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.theme_install_entry_limit' with parameters.
     * <pre>
     * message: The theme archive contains too many entries.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsThemeInstallEntryLimit(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_theme_install_entry_limit));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.theme_install_ratio_limit' with parameters.
     * <pre>
     * message: A file in the theme archive has an excessive compression ratio.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsThemeInstallRatioLimit(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_theme_install_ratio_limit));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.theme_install_zip_bomb_ratio' with parameters.
     * <pre>
     * message: The theme archive was rejected because its cumulative compression ratio indicates a zip bomb.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsThemeInstallZipBombRatio(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_theme_install_zip_bomb_ratio));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.theme_incompatible_fess_version' with parameters.
     * <pre>
     * message: This theme requires a newer version of Fess than this server.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsThemeIncompatibleFessVersion(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_theme_incompatible_fess_version));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.failed_to_generate_related_query' with parameters.
     * <pre>
     * message: Failed to generate related queries: {0}
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsFailedToGenerateRelatedQuery(String property, String arg0) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_failed_to_generate_related_query, arg0));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.related_query_generation_disabled' with parameters.
     * <pre>
     * message: Related queries cannot be generated because the search log or user info is disabled.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsRelatedQueryGenerationDisabled(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_related_query_generation_disabled));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.related_query_generation_in_progress' with parameters.
     * <pre>
     * message: Related queries are already being generated.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsRelatedQueryGenerationInProgress(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_related_query_generation_in_progress));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.tagtype_invalid_name' with parameters.
     * <pre>
     * message: Enter a tag name of 1 to {0} characters without control characters.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsTagtypeInvalidName(String property, String arg0) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_tagtype_invalid_name, arg0));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.tagtype_too_many_paths' with parameters.
     * <pre>
     * message: A tag can have up to {0} paths.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsTagtypeTooManyPaths(String property, String arg0) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_tagtype_too_many_paths, arg0));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.tagtype_already_exists' with parameters.
     * <pre>
     * message: A tag with the same name and owner already exists.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsTagtypeAlreadyExists(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_tagtype_already_exists));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.tagtype_changed_concurrently' with parameters.
     * <pre>
     * message: The tag was changed by someone else. Reload it and try again.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsTagtypeChangedConcurrently(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_tagtype_changed_concurrently));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.tagtype_too_many_tags' with parameters.
     * <pre>
     * message: too many tags: a user can have up to {0} tags
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsTagtypeTooManyTags(String property, String arg0) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_tagtype_too_many_tags, arg0));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.user_changed_concurrently' with parameters.
     * <pre>
     * message: The user was changed by someone else. Reload it and try again.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsUserChangedConcurrently(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_user_changed_concurrently));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.setting_changed_concurrently' with parameters.
     * <pre>
     * message: The setting was changed by someone else. Reload it and try again.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsSettingChangedConcurrently(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_setting_changed_concurrently));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.relatedcontent_invalid_regex' with parameters.
     * <pre>
     * message: The regular expression after "regex:" is invalid: {0}
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsRelatedcontentInvalidRegex(String property, String arg0) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_relatedcontent_invalid_regex, arg0));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.could_not_decrypt_password' with parameters.
     * <pre>
     * message: The stored password could not be decrypted with the current app.cipher.key. Enter the password again.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsCouldNotDecryptPassword(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_could_not_decrypt_password));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.property_required' with parameters.
     * <pre>
     * message: {0} is required.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsPropertyRequired(String property, String arg0) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_property_required, arg0));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.property_type_integer' with parameters.
     * <pre>
     * message: {0} must be an integer.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsPropertyTypeInteger(String property, String arg0) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_property_type_integer, arg0));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.property_type_long' with parameters.
     * <pre>
     * message: {0} must be a long.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsPropertyTypeLong(String property, String arg0) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_property_type_long, arg0));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.property_type_float' with parameters.
     * <pre>
     * message: {0} must be a float.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsPropertyTypeFloat(String property, String arg0) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_property_type_float, arg0));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.property_type_double' with parameters.
     * <pre>
     * message: {0} must be a double.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsPropertyTypeDouble(String property, String arg0) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_property_type_double, arg0));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.property_type_date' with parameters.
     * <pre>
     * message: {0} must be a date.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsPropertyTypeDate(String property, String arg0) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_property_type_date, arg0));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.property_type_array' with parameters.
     * <pre>
     * message: {0} must be an array.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsPropertyTypeArray(String property, String arg0) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_property_type_array, arg0));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.storage_file_upload_failure' with parameters.
     * <pre>
     * message: Failed to upload {0}.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsStorageFileUploadFailure(String property, String arg0) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_storage_file_upload_failure, arg0));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.storage_file_not_found' with parameters.
     * <pre>
     * message: The target file does not exist in the storage.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsStorageFileNotFound(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_storage_file_not_found));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.storage_file_download_failure' with parameters.
     * <pre>
     * message: Failed to download {0}.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsStorageFileDownloadFailure(String property, String arg0) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_storage_file_download_failure, arg0));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.storage_access_error' with parameters.
     * <pre>
     * message: Storage Access Error: {0}
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsStorageAccessError(String property, String arg0) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_storage_access_error, arg0));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.storage_no_upload_file' with parameters.
     * <pre>
     * message: Please specify a file to upload.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsStorageNoUploadFile(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_storage_no_upload_file));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.storage_directory_name_is_invalid' with parameters.
     * <pre>
     * message: The directory name is invalid.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsStorageDirectoryNameIsInvalid(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_storage_directory_name_is_invalid));
        return this;
    }

    /**
     * Add the created action message for the key 'errors.storage_tags_update_failure' with parameters.
     * <pre>
     * message: Failed to update tags of {0}.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addErrorsStorageTagsUpdateFailure(String property, String arg0) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(ERRORS_storage_tags_update_failure, arg0));
        return this;
    }

    /**
     * Add the created action message for the key 'success.update_crawler_params' with parameters.
     * <pre>
     * message: Updated parameters.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addSuccessUpdateCrawlerParams(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(SUCCESS_update_crawler_params));
        return this;
    }

    /**
     * Add the created action message for the key 'success.delete_doc_from_index' with parameters.
     * <pre>
     * message: Started a process to delete documents from an index.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addSuccessDeleteDocFromIndex(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(SUCCESS_delete_doc_from_index));
        return this;
    }

    /**
     * Add the created action message for the key 'success.crawling_info_delete_all' with parameters.
     * <pre>
     * message: Deleted session data.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addSuccessCrawlingInfoDeleteAll(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(SUCCESS_crawling_info_delete_all));
        return this;
    }

    /**
     * Add the created action message for the key 'success.start_crawl_process' with parameters.
     * <pre>
     * message: Started a crawl process.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addSuccessStartCrawlProcess(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(SUCCESS_start_crawl_process));
        return this;
    }

    /**
     * Add the created action message for the key 'success.create_crawling_config_at_wizard' with parameters.
     * <pre>
     * message: Created a crawling config {0}.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addSuccessCreateCrawlingConfigAtWizard(String property, String arg0) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(SUCCESS_create_crawling_config_at_wizard, arg0));
        return this;
    }

    /**
     * Add the created action message for the key 'success.failure_url_delete_all' with parameters.
     * <pre>
     * message: Deleted failure URLs.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addSuccessFailureUrlDeleteAll(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(SUCCESS_failure_url_delete_all));
        return this;
    }

    /**
     * Add the created action message for the key 'success.delete_file' with parameters.
     * <pre>
     * message: Deleted {0} file.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addSuccessDeleteFile(String property, String arg0) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(SUCCESS_delete_file, arg0));
        return this;
    }

    /**
     * Add the created action message for the key 'success.job_started' with parameters.
     * <pre>
     * message: Started a job: {0}.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addSuccessJobStarted(String property, String arg0) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(SUCCESS_job_started, arg0));
        return this;
    }

    /**
     * Add the created action message for the key 'success.job_stopped' with parameters.
     * <pre>
     * message: Stopped a job: {0}.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addSuccessJobStopped(String property, String arg0) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(SUCCESS_job_stopped, arg0));
        return this;
    }

    /**
     * Add the created action message for the key 'success.upload_synonym_file' with parameters.
     * <pre>
     * message: Uploaded a synonym file.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addSuccessUploadSynonymFile(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(SUCCESS_upload_synonym_file));
        return this;
    }

    /**
     * Add the created action message for the key 'success.upload_protwords_file' with parameters.
     * <pre>
     * message: Uploaded a protwords file.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addSuccessUploadProtwordsFile(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(SUCCESS_upload_protwords_file));
        return this;
    }

    /**
     * Add the created action message for the key 'success.upload_stopwords_file' with parameters.
     * <pre>
     * message: Uploaded a stopwords file.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addSuccessUploadStopwordsFile(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(SUCCESS_upload_stopwords_file));
        return this;
    }

    /**
     * Add the created action message for the key 'success.upload_stemmeroverride_file' with parameters.
     * <pre>
     * message: Uploaded a stemmer override file.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addSuccessUploadStemmeroverrideFile(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(SUCCESS_upload_stemmeroverride_file));
        return this;
    }

    /**
     * Add the created action message for the key 'success.upload_kuromoji_file' with parameters.
     * <pre>
     * message: Uploaded a Kuromoji file.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addSuccessUploadKuromojiFile(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(SUCCESS_upload_kuromoji_file));
        return this;
    }

    /**
     * Add the created action message for the key 'success.upload_elevate_word' with parameters.
     * <pre>
     * message: Uploaded an elevate word file.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addSuccessUploadElevateWord(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(SUCCESS_upload_elevate_word));
        return this;
    }

    /**
     * Add the created action message for the key 'success.upload_bad_word' with parameters.
     * <pre>
     * message: Uploaded a bad word file.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addSuccessUploadBadWord(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(SUCCESS_upload_bad_word));
        return this;
    }

    /**
     * Add the created action message for the key 'success.upload_mapping_file' with parameters.
     * <pre>
     * message: Uploaded a mapping file.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addSuccessUploadMappingFile(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(SUCCESS_upload_mapping_file));
        return this;
    }

    /**
     * Add the created action message for the key 'success.send_testmail' with parameters.
     * <pre>
     * message: Sent a test mail.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addSuccessSendTestmail(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(SUCCESS_send_testmail));
        return this;
    }

    /**
     * Add the created action message for the key 'success.job_log_delete_all' with parameters.
     * <pre>
     * message: Deleted job logs.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addSuccessJobLogDeleteAll(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(SUCCESS_job_log_delete_all));
        return this;
    }

    /**
     * Add the created action message for the key 'success.changed_password' with parameters.
     * <pre>
     * message: Changed your password.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addSuccessChangedPassword(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(SUCCESS_changed_password));
        return this;
    }

    /**
     * Add the created action message for the key 'success.started_data_update' with parameters.
     * <pre>
     * message: Started a data update process.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addSuccessStartedDataUpdate(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(SUCCESS_started_data_update));
        return this;
    }

    /**
     * Add the created action message for the key 'success.reindex_started' with parameters.
     * <pre>
     * message: Started re-indexing.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addSuccessReindexStarted(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(SUCCESS_reindex_started));
        return this;
    }

    /**
     * Add the created action message for the key 'success.bulk_process_started' with parameters.
     * <pre>
     * message: Started a bulk process.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addSuccessBulkProcessStarted(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(SUCCESS_bulk_process_started));
        return this;
    }

    /**
     * Add the created action message for the key 'success.print_thread_dump' with parameters.
     * <pre>
     * message: Printed a thread dump to a log file.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addSuccessPrintThreadDump(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(SUCCESS_print_thread_dump));
        return this;
    }

    /**
     * Add the created action message for the key 'success.install_plugin' with parameters.
     * <pre>
     * message: Installing plugin {0}.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addSuccessInstallPlugin(String property, String arg0) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(SUCCESS_install_plugin, arg0));
        return this;
    }

    /**
     * Add the created action message for the key 'success.delete_plugin' with parameters.
     * <pre>
     * message: Deleting plugin {0}.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addSuccessDeletePlugin(String property, String arg0) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(SUCCESS_delete_plugin, arg0));
        return this;
    }

    /**
     * Add the created action message for the key 'success.upload_file_to_storage' with parameters.
     * <pre>
     * message: Uploaded {0}.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addSuccessUploadFileToStorage(String property, String arg0) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(SUCCESS_upload_file_to_storage, arg0));
        return this;
    }

    /**
     * Add the created action message for the key 'success.sso_logout' with parameters.
     * <pre>
     * message: You have been logged out.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addSuccessSsoLogout(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(SUCCESS_sso_logout));
        return this;
    }

    /**
     * Add the created action message for the key 'success.update_storage_tags' with parameters.
     * <pre>
     * message: Updated tags of {0}.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addSuccessUpdateStorageTags(String property, String arg0) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(SUCCESS_update_storage_tags, arg0));
        return this;
    }

    /**
     * Add the created action message for the key 'success.upload_theme' with parameters.
     * <pre>
     * message: Theme uploaded: {0}
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addSuccessUploadTheme(String property, String arg0) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(SUCCESS_upload_theme, arg0));
        return this;
    }

    /**
     * Add the created action message for the key 'success.install_theme' with parameters.
     * <pre>
     * message: Theme installed: {0} {1}
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @param arg1 The parameter arg1 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addSuccessInstallTheme(String property, String arg0, String arg1) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(SUCCESS_install_theme, arg0, arg1));
        return this;
    }

    /**
     * Add the created action message for the key 'success.delete_theme' with parameters.
     * <pre>
     * message: Theme deleted: {0}
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addSuccessDeleteTheme(String property, String arg0) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(SUCCESS_delete_theme, arg0));
        return this;
    }

    /**
     * Add the created action message for the key 'success.change_default_theme' with parameters.
     * <pre>
     * message: Default theme changed to {0}
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addSuccessChangeDefaultTheme(String property, String arg0) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(SUCCESS_change_default_theme, arg0));
        return this;
    }

    /**
     * Add the created action message for the key 'success.clear_default_theme' with parameters.
     * <pre>
     * message: Default theme cleared
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addSuccessClearDefaultTheme(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(SUCCESS_clear_default_theme));
        return this;
    }

    /**
     * Add the created action message for the key 'success.reload_theme' with parameters.
     * <pre>
     * message: Theme registry reloaded
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addSuccessReloadTheme(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(SUCCESS_reload_theme));
        return this;
    }

    /**
     * Add the created action message for the key 'success.related_query_generated' with parameters.
     * <pre>
     * message: Generated {0} related queries ({1} existing terms skipped).
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @param arg0 The parameter arg0 for message. (NotNull)
     * @param arg1 The parameter arg1 for message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addSuccessRelatedQueryGenerated(String property, String arg0, String arg1) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(SUCCESS_related_query_generated, arg0, arg1));
        return this;
    }

    /**
     * Add the created action message for the key 'success.crud_create_crud_table' with parameters.
     * <pre>
     * message: Created the data.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addSuccessCrudCreateCrudTable(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(SUCCESS_crud_create_crud_table));
        return this;
    }

    /**
     * Add the created action message for the key 'success.crud_update_crud_table' with parameters.
     * <pre>
     * message: Updated the data.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addSuccessCrudUpdateCrudTable(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(SUCCESS_crud_update_crud_table));
        return this;
    }

    /**
     * Add the created action message for the key 'success.crud_delete_crud_table' with parameters.
     * <pre>
     * message: Deleted the data.
     * </pre>
     * @param property The property name for the message. (NotNull)
     * @return this. (NotNull)
     */
    public FessMessages addSuccessCrudDeleteCrudTable(String property) {
        assertPropertyNotNull(property);
        add(property, new UserMessage(SUCCESS_crud_delete_crud_table));
        return this;
    }
}
