<#import "template.ftl" as layout>
<#import "buttons.ftl" as buttons>
<@layout.registrationLayout displayMessage=false; section>
  <#if section = "header">
    ${msg("loginMethodsTitle")}
  <#elseif section = "form">
    <div class="liqidator">
    <p>${msg(recovery?then("loginMethodsRecovery", "loginMethodsText"))}</p>
    <form action="${url.loginAction}" method="post" class="${properties.kcFormClass!}">
      <#if passkeys?has_content || hasPassword>
        <h2 id="existing-methods">${msg("loginMethodsExisting")}</h2>
        <ul aria-labelledby="existing-methods">
          <#list passkeys as passkey>
            <li>
              ${msg("loginMethodPasskey", passkey.name()!"")}
              <#if passkey.old() && canFinish>
                <button class="${properties.kcButtonSecondaryClass!}" name="remove" value="${passkey.id()}" type="submit"
                        aria-label="${msg("removePasskey", passkey.name()!"")}">${msg("doRemove")}</button>
              </#if>
            </li>
          </#list>
          <#if hasPassword><li>${msg("password")}</li></#if>
        </ul>
      </#if>
      <@buttons.actionGroup>
        <#if canFinish><@buttons.button id="finish" label="finish" name="choice" value="finish"/></#if>
        <@buttons.button id="create-passkey" label=passkeys?has_content?then("createAnotherPasskey", "createPasskey") name="choice" value="passkey" type=canFinish?then("secondary", "primary")/>
        <@buttons.button id="set-password" label=hasPassword?then("changePassword", "setPassword") name="choice" value="password" type="secondary"/>
      </@buttons.actionGroup>
    </form>
    </div>
  </#if>
</@layout.registrationLayout>
