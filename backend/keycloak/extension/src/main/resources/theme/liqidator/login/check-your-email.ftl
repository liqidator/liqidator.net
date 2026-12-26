<#import "template.ftl" as layout>
<#import "buttons.ftl" as buttons>
<@layout.registrationLayout displayMessage=false; section>
  <#if section = "header">
    ${msg("checkYourEmailTitle")}
  <#elseif section = "form">
    <div class="liqidator">
    <p>${msg("checkYourEmailText", sentTo)}</p>
    <p>${msg("checkYourEmailNothing")}</p>
    <form action="${url.loginAction}" method="post" class="${properties.kcFormClass!}">
      <@buttons.actionGroup>
        <@buttons.button id="send-again" label="sendAgain" type="secondary"/>
      </@buttons.actionGroup>
    </form>
    <p><a href="${url.loginRestartFlowUrl}">${msg("backToLogin")}</a></p>
    </div>
  </#if>
</@layout.registrationLayout>
