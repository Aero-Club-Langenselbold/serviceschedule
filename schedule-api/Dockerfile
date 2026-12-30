FROM docker.io/library/eclipse-temurin:25-jre

RUN groupadd scheduler -g 1002 && useradd -ms /bin/bash scheduler -u 1001 -g 1002

USER scheduler

COPY --chown=1001:1002 target/schedule-api.jar /usr/app/

WORKDIR /usr/app

RUN touch schedule-api.jar && mkdir data

# no value depends on the time zone of the server (see ClubClock); fixed so that a new base image changes nothing
ENV TZ=UTC

# native access: the decoder of the GRIB files (libaec)
ENTRYPOINT ["java", "-Duser.timezone=UTC", "-Djava.net.preferIPv4Stack=true", "--enable-native-access=ALL-UNNAMED", "-jar", "schedule-api.jar"]
