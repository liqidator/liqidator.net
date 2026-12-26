<#-- Shown only by ChooseLoginMethods: the realm switches off every other way to edit the profile. -->
<#import "template.ftl" as layout>
<#import "user-profile-commons.ftl" as userProfileCommons>
<#import "buttons.ftl" as buttons>
<#-- The address is proven and cannot be changed, so it is text and not a field. -->
<#global profile = { "attributes": profile.attributes?filter(a -> a.name != "email" && a.name != "username"), "html5DataAnnotations": {} }>
<@layout.registrationLayout displayMessage=false displayRequiredFields=true; section>
  <#if section = "header">
    ${msg("yourDetailsTitle")}
  <#elseif section = "form">
    <div class="liqidator">
    <p>${msg("yourDetailsText", address)}</p>
    <form action="${url.loginAction}" method="post" class="${properties.kcFormClass!}">
      <@userProfileCommons.userProfileFormFields/>
      <@buttons.actionGroup>
        <@buttons.button id="confirm-details" label="doContinue"/>
      </@buttons.actionGroup>
    </form>
    </div>
  </#if>
</@layout.registrationLayout>
