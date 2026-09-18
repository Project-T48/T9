FROM mcr.microsoft.com/windows/servercore:ltsc2022
RUN powershell -Command Add-WindowsFeature Web-Server
EXPOSE 8080 9990

LABEL maintainer="t48project@gmail.com"
LABEL author="Alex De Jong for Project-T48"
LABEL Date="2024-03-17"
SHELL ["powershell", "-Command", "$ErrorActionPreference = 'Stop'; $ProgressPreference = 'SilentlyContinue';"]

ENV JAVA_HOME C:\\jdk
ENV javaVersion https://download.oracle.com/java/21/latest/jdk-21_windows-x64_bin.zip
# part wildFly
ENV WILDFLY_VERSION=31.0.1.Final
ENV WILDFLY_SHA1=fa12bffce558c29a80372b6d91e830189260ea5d
ENV WILDFLY_URL=https://github.com/wildfly/wildfly/releases/download/${WILDFLY_VERSION}/wildfly-${WILDFLY_VERSION}.zip
ENV WILDLY_ZIP wildfly.zip

RUN $newPath = ('{0}\bin;{1}' -f $env:JAVA_HOME, $env:PATH); \
Write-Host ('Updating PATH: {0}' -f $newPath); \
setx /M PATH $newPath;

RUN [Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12;\
Invoke-WebRequest -Uri $env:javaVersion -OutFile jdk.zip;
RUN Expand-Archive jdk.zip -DestinationPath C:\ ;
RUN Move-Item C:\jdk-* $env:JAVA_HOME;
RUN Remove-Item -Force jdk.zip;

RUN Write-Host "Downloading $env:WILDFLY_url" ;\
[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12; \
Invoke-WebRequest -Uri $env:WILDFLY_url -OutFile $env:WILDLY_ZIP ;

RUN Write-Host 'File verify:'; \
if ((Get-FileHash $env:WILDLY_ZIP -Algorithm SHA1).Hash -ne $env:WILDFLY_SHA1) { \
        Write-Host 'FAILED!'; \
		Write-Host "got $(Get-FileHash $env:WILDLY_ZIP -Algorithm SHA1).Hash"; \
        exit 1; \
    };
#    Expand-Archive $file -DestinationPath C:/wildfly-$env:WILDFLY_VERSION; `
#    Move-Item wildfly-$env:WILDFLY_VERSION $env:JBOSS_HOME; `
RUN Write-Host 'File other run :';
RUN Expand-Archive $env:WILDLY_ZIP -DestinationPath C:\ ;
RUN Move-Item C:\wildFly-* C:\wildFly;
RUN Remove-Item -Force $env:WILDLY_ZIP;
RUN Remove-Item -Force C:\wildFly-* ;

RUN Write-Host 'ADD war';
COPY build/libs/DnsUpdater.war C:/wildfly/standalone/deployments/DnsUpdater.war
RUN Write-Host 'COPY user';
WORKDIR C:/wildfly
COPY mgmt-users.properties domain/configuration/mgmt-users.properties
COPY mgmt-users.properties standalone/configuration/mgmt-users.properties

COPY mgmt-groups.properties domain/configuration/mgmt-groups.properties
COPY mgmt-groups.properties standalone/configuration/mgmt-groups.properties

RUN Write-Host 'Done';

WORKDIR C:/wildfly/bin
CMD ["standalone.bat", "-b", "0.0.0.0" ,"-bmanagement","0.0.0.0"]