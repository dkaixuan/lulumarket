// SPDX-License-Identifier: MIT
pragma solidity ^0.8.20;

import {ERC721} from "@openzeppelin/contracts/token/ERC721/ERC721.sol";
import {ERC721URIStorage} from "@openzeppelin/contracts/token/ERC721/extensions/ERC721URIStorage.sol";
import {Ownable} from "@openzeppelin/contracts/access/Ownable.sol";

/// @title LuLuNFT - 可铸造的 ERC721
/// @notice 支持任意用户付费铸造，每个 token 携带 metadata URI
contract LuLuNFT is ERC721URIStorage, Ownable {
    uint256 public nextTokenId;
    uint256 public mintFee = 0.001 ether;

    event Minted(address indexed to, uint256 indexed tokenId, string uri);

    constructor(address initialOwner) ERC721("LuLuNFT", "LNFT") Ownable(initialOwner) {}

    /// @notice 公开铸造
    function mint(string calldata uri) external payable returns (uint256 tokenId) {
        require(msg.value >= mintFee, "insufficient fee");
        tokenId = nextTokenId++;
        _safeMint(msg.sender, tokenId);
        _setTokenURI(tokenId, uri);
        emit Minted(msg.sender, tokenId, uri);
    }

    function setMintFee(uint256 fee) external onlyOwner {
        mintFee = fee;
    }

    function withdraw(address payable to) external onlyOwner {
        to.transfer(address(this).balance);
    }
}
