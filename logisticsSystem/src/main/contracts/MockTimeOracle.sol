// SPDX-License-Identifier: MIT
pragma solidity ^0.4.25;

import "./AggregatorInterface.sol";

contract MockTimeOracle is AggregatorInterface {
    int256 private _answer;
    uint256 private _timestamp;
    uint256 private _roundId;

    constructor() public {
        _update(int256(now), now, 1);
    }

    function latestAnswer() external view returns (int256) {
        return _answer;
    }

    function latestTimestamp() external view returns (uint256) {
        return _timestamp;
    }

    function latestRound() external view returns (uint256) {
        return _roundId;
    }

    function getAnswer(uint256) external view returns (int256) {
        return _answer;
    }

    function getTimestamp(uint256) external view returns (uint256) {
        return _timestamp;
    }

    function updateAnswer(int256 answer) external {
        _update(answer, now, _roundId + 1);
    }

    function _update(int256 answer, uint256 timestamp, uint256 roundId) internal {
        _answer = answer;
        _timestamp = timestamp;
        _roundId = roundId;
        emit AnswerUpdated(answer, roundId, timestamp);
    }
}