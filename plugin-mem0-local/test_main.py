"""plugin-mem0-local 接口契约测试：用假 Memory 校验请求映射与响应归一化，不依赖真实模型。"""

import os

os.environ["MEM0_SKIP_WARMUP"] = "1"

from fastapi.testclient import TestClient

import main


class FakeMemory:
    def __init__(self) -> None:
        self.added = None
        self.searched = None
        self.listed = None
        self.updated = None
        self.deleted = None
        self.items = [
            {"id": "m1", "memory": "用户叫小林", "metadata": {"memory_source": "explicit"}},
            {"id": "m2", "memory": "偏好简洁回复", "metadata": {"memory_source": "profile"}},
            {"id": "m3", "memory": "用户在郑州", "metadata": {"memory_source": "auto"}},
        ]

    def add(self, messages, user_id, agent_id, run_id, metadata, infer=True, expiration_date=None):
        self.added = {
            "messages": messages,
            "user_id": user_id,
            "agent_id": agent_id,
            "run_id": run_id,
            "metadata": metadata,
            "infer": infer,
            "expiration_date": expiration_date,
        }
        return {"results": [{"id": "m1", "memory": "用户叫小林", "event": "ADD"}]}

    def search(self, query, filters, limit):
        self.searched = {"query": query, "filters": filters, "limit": limit}
        return {"results": self.items}

    def get_all(self, filters, top_k, show_expired):
        self.listed = {"filters": filters, "top_k": top_k, "show_expired": show_expired}
        return {"results": self.items}

    def get(self, memory_id):
        for item in self.items:
            if item["id"] == memory_id:
                return item
        return None

    def update(self, memory_id, **kwargs):
        self.updated = {"memory_id": memory_id, "kwargs": kwargs}
        return {"message": "Memory updated successfully!"}

    def delete(self, memory_id):
        self.deleted = memory_id
        return {"message": "Memory deleted successfully!"}


def client_with(fake: FakeMemory) -> TestClient:
    main.app.dependency_overrides[main.get_memory] = lambda: fake
    return TestClient(main.app)


def test_add_maps_request_fields():
    fake = FakeMemory()
    response = client_with(fake).post("/memories", json={
        "messages": [
            {"role": "user", "content": "我叫小林"},
            {"role": "assistant", "content": "记住了"},
        ],
        "user_id": "cli",
        "agent_id": "general",
        "run_id": "s1",
        "metadata": {"turn_id": "t1"},
        "infer": False,
        "expiration_date": "2026-12-31",
    })

    assert response.status_code == 200
    assert fake.added["user_id"] == "cli"
    assert fake.added["agent_id"] == "general"
    assert fake.added["run_id"] == "s1"
    assert fake.added["metadata"] == {"turn_id": "t1"}
    assert fake.added["infer"] is False
    assert fake.added["expiration_date"] == "2026-12-31"
    assert fake.added["messages"][0] == {"role": "user", "content": "我叫小林"}


def test_search_normalizes_results_and_filters_source():
    fake = FakeMemory()
    response = client_with(fake).post("/search", json={
        "query": "我叫什么",
        "user_id": "cli",
        "agent_id": "general",
        "limit": 2,
        "memory_source": "auto",
    })

    assert response.status_code == 200
    assert fake.searched == {
        "query": "我叫什么",
        "filters": {"user_id": "cli", "agent_id": "general"},
        "limit": 6,
    }
    body = response.json()
    assert [item["id"] for item in body["results"]] == ["m3"]


def test_search_without_source_returns_all():
    fake = FakeMemory()
    response = client_with(fake).post("/search", json={
        "query": "x", "user_id": "cli", "limit": 2,
    })

    assert response.status_code == 200
    assert fake.searched["limit"] == 2
    assert len(response.json()["results"]) == 2


def test_list_maps_filters_and_source():
    fake = FakeMemory()
    response = client_with(fake).get("/memories", params={
        "user_id": "default", "agent_id": "shared", "limit": 10, "memory_source": "explicit",
    })

    assert response.status_code == 200
    assert fake.listed == {
        "filters": {"user_id": "default", "agent_id": "shared"},
        "top_k": 10,
        "show_expired": True,
    }
    assert [item["id"] for item in response.json()["results"]] == ["m1"]


def test_get_by_id_returns_normalized_item():
    fake = FakeMemory()
    response = client_with(fake).get("/memories/m3")

    assert response.status_code == 200
    assert response.json()["result"]["memory"] == "用户在郑州"
    assert response.json()["result"]["metadata"]["memory_source"] == "auto"


def test_get_by_id_missing_returns_404():
    response = client_with(FakeMemory()).get("/memories/nope")
    assert response.status_code == 404


def test_patch_only_sends_provided_fields():
    fake = FakeMemory()
    response = client_with(fake).patch("/memories/m1", json={
        "metadata": {"memory_status": "deleted", "deleted_at": "2026-11-25T10:00:00"},
    })

    assert response.status_code == 200
    assert fake.updated == {
        "memory_id": "m1",
        "kwargs": {"metadata": {"memory_status": "deleted", "deleted_at": "2026-11-25T10:00:00"}},
    }


def test_patch_empty_body_rejected():
    response = client_with(FakeMemory()).patch("/memories/m1", json={})
    assert response.status_code == 400


def test_delete_maps_id():
    fake = FakeMemory()
    response = client_with(fake).delete("/memories/m1")

    assert response.status_code == 200
    assert fake.deleted == "m1"


def test_missing_user_id_is_rejected():
    response = client_with(FakeMemory()).post("/search", json={"query": "x"})
    assert response.status_code == 422
