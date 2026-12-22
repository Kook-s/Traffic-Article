# Traffic Article

고트래픽 게시판 환경을 가정해 Spring Boot, MySQL, Redis, Kafka 기반으로 도메인별 서비스를 분리하고, CQRS와 이벤트 기반 동기화 구조를 적용해 조회 부하 분산과 확장성을 검증한 프로젝트입니다.

## Tech Stack

| Category | Tech |
| --- | --- |
| Language | Java 17 |
| Framework | Spring Boot 3.5.7 |
| Database | MySQL |
| ORM | JPA |
| Cache / Lock | Redis |
| Messaging | Kafka |
| Test / Load Test | JUnit 5, k6 |

## Project Structure

```bash
common
├── data-serializer
├── event
├── outbox-message-relay
└── snowflake

service
├── article
├── article-read
├── comment
├── hot-article
├── like
└── view
```

## 핵심 구현

### 1. CQRS 기반 조회 전용 서비스 분리

게시글 조회 요청이 쓰기 DB까지 유입되며 발생하던 조회 병목을 줄이기 위해 `article-read` 조회 전용 서비스를 분리했습니다.

- 게시글 생성/수정/삭제는 `article` 서비스에서 처리
- 게시글 상세/목록 조회는 `article-read` 서비스에서 처리
- `article-read`는 Kafka 이벤트를 소비해 조회 전용 Query Model을 갱신
- 조회 화면에 필요한 게시글 정보, 댓글 수, 좋아요 수, 조회수를 한 응답으로 제공

```mermaid
flowchart LR
    Client[Client]
    Article[article service]
    Comment[comment service]
    Like[like service]
    View[view service]
    Kafka[Kafka]
    Read[article-read service]
    Hot[hot-article service]
    Redis[(Redis Query Model)]

    Client -- "write" --> Article
    Client -- "read" --> Read
    Article -- "article event" --> Kafka
    Comment -- "comment event" --> Kafka
    Like -- "like event" --> Kafka
    View -- "view event" --> Kafka
    Kafka -- "article, comment, like" --> Read
    Kafka -- "all events" --> Hot
    Read --> Redis
    Read -- "view count (HTTP, cached)" --> View
```

### 2. 도메인별 서비스 분리와 Kafka 이벤트 기반 동기화

게시글, 댓글, 좋아요, 조회수 도메인을 서비스별로 분리하고 Kafka 이벤트 기반 비동기 동기화 구조를 적용했습니다. 조회 모델은 게시글, 댓글, 좋아요 이벤트를 구독하고, 인기글 모델은 조회수 이벤트까지 구독해 필요한 데이터를 갱신합니다. 조회 모델의 조회수는 이벤트가 아니라 view 서비스를 호출해 가져오며, 1초 Logical TTL 캐시를 적용했습니다.

| Domain | Service | Event Topic |
| --- | --- | --- |
| 게시글 | article | `board-article` |
| 댓글 | comment | `board-comment` |
| 좋아요 | like | `board-like` |
| 조회수 | view | `board-view` |

### 3. Redis Query Model과 Sorted Set 기반 목록 캐시

조회 시 반복적으로 발생하던 DB 조회 부하를 줄이기 위해 `article-read` 서비스에 Redis 기반 Query Model을 구성했습니다.

- 게시글 상세 Query Model: 게시글 본문, 댓글 수, 좋아요 수를 함께 저장
- 게시판별 게시글 목록: Redis Sorted Set에 게시글 ID 저장
- 무한스크롤: `lastArticleId` 기준 다음 목록 조회
- 게시글 ID는 19자리 padding 문자열로 저장해 lexicographical range 조회가 가능하도록 구성

### 4. Cache Stampede 방지 캐시 구조

Cache Stampede로 인해 동시에 원본 데이터를 재조회하던 문제를 완화하기 위해 조회수 캐시에 Logical TTL과 Physical TTL을 분리하고, 분산락 기반 캐시 갱신 구조를 적용했습니다.

- Logical TTL: 데이터가 논리적으로 만료되었는지 판단하는 기준
- Physical TTL: Redis에서 데이터가 실제로 제거되는 시점
- Logical TTL 만료 후에도 Physical TTL이 남아 있으면 stale cache를 즉시 응답
- 분산락을 획득한 단일 요청만 원본 데이터를 재조회하고 캐시 갱신
- 락 획득에 실패한 요청은 원본 데이터에 접근하지 않고 기존 캐시 반환

```mermaid
sequenceDiagram
    autonumber
    participant C as Client
    participant Cache as Redis Cache
    participant Lock as Distributed Lock
    participant Origin as Origin Data

    C->>Cache: cache get
    Cache-->>C: logically expired data
    C->>Lock: try lock
    alt lock success
        C->>Origin: reload origin data
        Origin-->>C: fresh data
        C->>Cache: refresh cache
        C-->>C: return fresh data
    else lock fail
        C-->>C: return stale cache
    end
```

### 5. Outbox 패턴 기반 비동기 이벤트 발행

DB 반영 이후 이벤트 발행 실패로 인해 데이터 정합성이 깨질 수 있는 문제를 줄이기 위해 Outbox 패턴을 적용했습니다.

- 도메인 데이터 변경과 Outbox 이벤트 저장을 같은 DB 트랜잭션에서 처리
- 트랜잭션 커밋 이후 MessageRelay가 Kafka로 이벤트 발행
- 즉시 발행되지 않은 Outbox 이벤트는 scheduled relay가 재조회해 발행
- Kafka 전송 성공 후 Outbox row 삭제
- `shard_key` 기반으로 pending event 처리 범위를 분산할 수 있도록 구성

```mermaid
flowchart LR
    Client[Client]
    Tx[DB Transaction]
    Data[(Domain Table)]
    Outbox[(Outbox Table)]
    Relay[MessageRelay]
    Kafka[Kafka]

    Client --> Tx
    Tx --> Data
    Tx --> Outbox
    Outbox --> Relay
    Relay --> Kafka
```

## 성과

| 검증 항목 | 결과 |
| --- | --- |
| Cache Stampede 방지 | 만료된 조회수 캐시에 동시 요청 100건을 5회 반복, 500건 모두 성공, 매회 원본 조회 1회 |
| Snowflake ID 생성 | 1,000,000건을 246ms 내 생성, 중복 없는 고유 ID 발급 검증 |
| 목록 조회 API 부하 테스트 | 100 VUs, 2분 조건에서 article, article-read 서비스 모두 100% 성공률 유지 |

모든 수치는 단일 로컬 장비에서 측정한 결과이며 운영 환경의 처리 용량을 뜻하지 않습니다.

## 성과 검증 근거

| 항목 | 위치 |
| --- | --- |
| Cache Stampede k6 스크립트와 결과 | `k6_scripts/cache-stampede-logical-ttl.js`, `k6_scripts/results/cache-stampede-after-*summary.json` |
| 캐시 갱신 단위 테스트 | `service/article-read/src/test/java/io/board/articleread/cache/OptimizedCacheDoubleCheckTest.java` |
| Snowflake ID 중복/성능 테스트 | `common/snowflake/src/test/java/io/board/common/outboxmessagerelay/SnowflakeTest.java` |
| 목록 조회 k6 부하 테스트 스크립트 | `k6_scripts/api-article-read-all.js` |

## 주요 API 문서

Swagger 문서는 `doc/swagger` 아래에 서비스별로 정리되어 있습니다.

- [Article](./doc/swagger/article-docs.yaml)
- [Article Read](./doc/swagger/readarticle-docs.yaml)
- [Comment](./doc/swagger/comment-docs.yaml)
- [Like](./doc/swagger/like-docs.yaml)
- [View](./doc/swagger/view-docs.yaml)
- [Hot Article](./doc/swagger/hotarticle-docs.yaml)

ERD 문서는 [doc/ERD.md](./doc/ERD.md)에서 확인할 수 있습니다.

## How To Run

Docker compose 파일은 별도로 두지 않고 MySQL, Redis, Kafka를 개별 실행합니다.

### 1. Run MySQL / Redis / Kafka

```bash
docker run --name board-mysql -e MYSQL_ROOT_PASSWORD=root -d -p 3306:3306 mysql:8.0.38
docker run --name board-redis -d -p 6379:6379 redis:7.4
docker run -d --name board-kafka -p 9092:9092 apache/kafka:3.8.0
```

### 2. Run Spring Boot Service

```bash
./gradlew :service:<project name>:bootRun
```

예시:

```bash
./gradlew :service:article:bootRun
./gradlew :service:article-read:bootRun
```

### 3. Run Load Test

```bash
k6 run k6_scripts/api-article-read-all.js
```

