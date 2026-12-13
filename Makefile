COMPOSE := docker compose -f infra/local/compose.yaml

.PHONY: help up down reset build test check

help:            ## Show targets
	@grep -E '^[a-z-]+:.*##' $(MAKEFILE_LIST) | sed 's/:.*## /\t/'

up:              ## Start the local stack (control plane + one Postgres per demo bank)
	$(COMPOSE) up -d --wait

down:            ## Stop the local stack, keeping data
	$(COMPOSE) down

reset:           ## Stop the local stack and delete its data
	$(COMPOSE) down -v

build:           ## Build and test everything (Java and TypeScript)
	./gradlew build
	pnpm install --frozen-lockfile
	pnpm typecheck

test:            ## Run the Java tests
	./gradlew test

check: build     ## Everything CI runs
