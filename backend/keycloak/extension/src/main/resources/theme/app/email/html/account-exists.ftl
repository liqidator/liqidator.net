<#import "template.ftl" as layout>
<@layout.emailLayout>
${kcSanitize(msg("accountExistsBodyHtml", realmName))?no_esc}
</@layout.emailLayout>
