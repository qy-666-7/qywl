# 物流区块链系统 — ER 图

```mermaid
erDiagram
    Wuliu {
        bigint id PK
        varchar address UK
        varchar name
        varchar email UK
        int role
        bool is_active
        datetime created_at
        datetime updated_at
    }

    UserInfo_Chain {
        address user_addr PK
        string name
        string email
        string role
        bool is_active
    }

    BasicOrder {
        int order_id PK
        address shipper FK
        address receiver FK
        string status
        int driver_count
    }

    StringInfo {
        int order_id PK_FK
        string from_location
        string to_location
        string shipper_name
        string shipper_phone
        string receiver_name
        string receiver_phone
    }

    DriverInfo {
        int order_id PK_FK
        address driver1 FK
        address driver2 FK
        address driver3 FK
        address driver4 FK
        address driver5 FK
    }

    DeliveryData {
        int order_id PK_FK
        int segment PK
        string photo_hash
        int weight
        int timestamp
    }

    StatusHistory {
        int order_id PK_FK
        int seq PK
        string status
        int timestamp
    }

    UserOrders {
        address user_addr PK_FK
        int order_id PK_FK
    }

    Wuliu one to one UserInfo_Chain : mirrors
    UserInfo_Chain one to many BasicOrder : creates
    UserInfo_Chain one to many BasicOrder : receives
    BasicOrder one to one StringInfo : details
    BasicOrder one to one DriverInfo : assigns
    BasicOrder one to many DeliveryData : has
    BasicOrder one to many StatusHistory : tracks
    UserInfo_Chain one to many DriverInfo : drives
    UserInfo_Chain one to many UserOrders : participates
    BasicOrder one to many UserOrders : contains
```
